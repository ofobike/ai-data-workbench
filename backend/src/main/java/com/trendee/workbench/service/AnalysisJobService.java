package com.trendee.workbench.service;

import com.trendee.workbench.exception.AnalysisException;
import com.trendee.workbench.exception.BadRequestException;
import com.trendee.workbench.exception.NotFoundException;
import com.trendee.workbench.util.TimeUtil;
import com.trendee.workbench.config.AsyncConfig;
import com.trendee.workbench.dto.ApiDtos.JobView;
import com.trendee.workbench.dto.ApiDtos.ReanalyzeResponse;
import com.trendee.workbench.model.AnalysisInput;
import com.trendee.workbench.model.AnalysisJobRow;
import com.trendee.workbench.model.AnalysisMode;
import com.trendee.workbench.model.JobStatus;
import com.trendee.workbench.model.JobType;
import com.trendee.workbench.model.SeedModels.AssetRow;
import com.trendee.workbench.model.SeedModels.CollectionRecordRow;
import com.trendee.workbench.model.SeedModels.ExpectedTaskRow;
import com.trendee.workbench.mapper.JobMapper;
import com.trendee.workbench.service.TaskFactService.TaskFactIndex;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;

/**
 * 重新解析任务服务。
 * 提交流程：参数与幂等检查 → 插入 analysis_jobs(QUEUED) → 线程池异步执行；
 * 后台流程：CAS QUEUED→RUNNING → 调用 analyzer/校验 → 写入新 result_version → SUCCEEDED/FAILED。
 */
@Service
public class AnalysisJobService {

    private static final Logger log = LoggerFactory.getLogger(AnalysisJobService.class);
    private static final int MAX_ERROR_LENGTH = 1000;

    private final JobMapper jobMapper;
    private final TaskFactService taskFactService;
    private final AnalysisResultWriter analysisResultWriter;
    private final ViewMapper viewMapper;
    private final ThreadPoolTaskExecutor analysisExecutor;
    private final Object jobCreationLock = new Object();

    public AnalysisJobService(
            JobMapper jobMapper,
            TaskFactService taskFactService,
            AnalysisResultWriter analysisResultWriter,
            ViewMapper viewMapper,
            @Qualifier(AsyncConfig.ANALYSIS_EXECUTOR) ThreadPoolTaskExecutor analysisExecutor) {
        this.jobMapper = jobMapper;
        this.taskFactService = taskFactService;
        this.analysisResultWriter = analysisResultWriter;
        this.viewMapper = viewMapper;
        this.analysisExecutor = analysisExecutor;
    }

    /**
     * 提交重新解析。幂等优先级：Idempotency-Key 重放 > 同一 capture 活跃 job > 新建 job。
     * 不同 capture 复用同一个 Idempotency-Key 会返回 400，避免误返回别的任务结果。
     */
    public ReanalyzeResponse startReparse(String captureId, String rawRequestId) {
        String requestId = normalizeRequestId(rawRequestId);
        synchronized (jobCreationLock) {
            // 1. 幂等键重放：同 key 且同 capture 时直接返回原 job
            if (requestId != null) {
                Optional<AnalysisJobRow> existingByRequest = jobMapper.findByRequestId(requestId);
                if (existingByRequest.isPresent()) {
                    AnalysisJobRow existing = existingByRequest.get();
                    if (!captureId.equals(existing.captureId())) {
                        throw new BadRequestException("该 Idempotency-Key 已被其他 capture 使用");
                    }
                    return new ReanalyzeResponse(viewMapper.jobView(existing), true);
                }
            }
            // 2. 加载 capture 与事实索引，capture 不存在返回 404
            TaskFactIndex index = taskFactService.loadIndex();
            CollectionRecordRow capture = index.capturesById().get(captureId);
            if (capture == null) {
                throw new NotFoundException("capture 不存在：" + captureId);
            }
            // 3. 同一 capture 已有 QUEUED/RUNNING job 时返回原 job，防止并发重复解析
            Optional<AnalysisJobRow> activeJob = jobMapper.findActiveReparseJob(captureId);
            if (activeJob.isPresent()) {
                return new ReanalyzeResponse(viewMapper.jobView(activeJob.get()), true);
            }
            // 4. 写入 QUEUED job 并提交线程池异步执行
            String now = TimeUtil.now();
            AnalysisMode mode = analysisResultWriter.analyzer().mode();
            AnalysisJobRow job = new AnalysisJobRow(
                    newJobId(),
                    JobType.REPARSE.name(),
                    capture.taskKey(),
                    captureId,
                    requestId,
                    JobStatus.QUEUED.name(),
                    mode.name(),
                    null,
                    null,
                    now,
                    null,
                    null);
            jobMapper.insertJob(job);
            String jobId = job.jobId();
            analysisExecutor.execute(() -> runReparseJob(jobId));
            return new ReanalyzeResponse(viewMapper.jobView(job), false);
        }
    }

    /** 查询异步任务状态，job 不存在返回 404。 */
    public JobView getJob(String jobId) {
        AnalysisJobRow row = jobMapper.findJob(jobId)
                .orElseThrow(() -> new NotFoundException("异步任务不存在：" + jobId));
        return viewMapper.jobView(row);
    }

    /**
     * 异步执行体：任何异常都落库为 FAILED + error_message，不把失败结果写成有效 analysis_results。
     * 即使 markJobRunning 返回 0（被其他线程处理）也会直接退出，防止同一 job 重复执行。
     */
    private void runReparseJob(String jobId) {
        try {
            // 1. CAS 抢占 job：只有 QUEUED 能进入 RUNNING，返回 0 表示被其他线程处理
            int claimed = jobMapper.markJobRunning(jobId, TimeUtil.now());
            if (claimed == 0) {
                return;
            }
            AnalysisJobRow job = jobMapper.findJob(jobId)
                    .orElseThrow(() -> new AnalysisException("任务记录不存在：" + jobId));
            log.info("重新解析任务 {} 开始：taskKey={}，captureId={}", jobId, job.taskKey(), job.captureId());
            // 2. 加载任务、资产、原始回答，构造只读分析输入
            TaskFactIndex index = taskFactService.loadIndex();
            CollectionRecordRow capture = index.capturesById().get(job.captureId());
            if (capture == null) {
                throw new AnalysisException("capture 不存在：" + job.captureId());
            }
            ExpectedTaskRow task = index.expectedByKey().get(job.taskKey());
            if (task == null) {
                throw new AnalysisException("任务不存在：" + job.taskKey());
            }
            AssetRow asset = index.assetsById().get(task.assetId());
            AnalysisInput input = new AnalysisInput(
                    task.taskKey(),
                    asset == null ? task.assetId() : asset.assetName(),
                    asset == null ? null : asset.brandName(),
                    task.question(),
                    capture.rawAnswer(),
                    capture.sourceUrl());
            // 3. 调用分析器、校验证据并写入新的 result_version
            String resultId = analysisResultWriter.analyzeAndPersist(input, capture);
            // 4. 成功回写 SUCCEEDED；异常统一落库 FAILED 与错误原因，不产生有效结果
            jobMapper.markJobSucceeded(jobId, resultId, TimeUtil.now());
            log.info("重新解析任务 {} 成功：taskKey={}，resultId={}", jobId, job.taskKey(), resultId);
        } catch (Exception ex) {
            log.warn("重新解析任务 {} 失败：{}", jobId, ex.getMessage(), ex);
            String message = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
            try {
                jobMapper.markJobFailed(jobId, truncate(message), TimeUtil.now());
            } catch (Exception updateEx) {
                log.error("将重新解析任务 {} 标记为 FAILED 失败", jobId, updateEx);
            }
        }
    }

    private static String normalizeRequestId(String rawRequestId) {
        if (rawRequestId == null || rawRequestId.isBlank()) {
            return null;
        }
        String requestId = rawRequestId.trim();
        if (requestId.length() > 128) {
            throw new BadRequestException("Idempotency-Key 长度不能超过 128 个字符");
        }
        return requestId;
    }

    private static String newJobId() {
        return "JOB-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase(Locale.ROOT);
    }

    private static String truncate(String message) {
        return message.length() <= MAX_ERROR_LENGTH ? message : message.substring(0, MAX_ERROR_LENGTH);
    }
}
