package com.trendee.workbench.service;

import com.trendee.workbench.exception.AnalysisException;
import com.trendee.workbench.exception.BadRequestException;
import com.trendee.workbench.exception.NotFoundException;
import com.trendee.workbench.util.TimeUtil;
import com.trendee.workbench.config.AsyncConfig;
import com.trendee.workbench.dto.ApiDtos.RecoveryActionView;
import com.trendee.workbench.dto.ApiDtos.RecoveryStartResponse;
import com.trendee.workbench.model.AnalysisInput;
import com.trendee.workbench.model.AnalysisJobRow;
import com.trendee.workbench.model.AnalysisMode;
import com.trendee.workbench.model.InspectionAnomalyRow;
import com.trendee.workbench.model.JobStatus;
import com.trendee.workbench.model.JobType;
import com.trendee.workbench.model.RecoveryActionRow;
import com.trendee.workbench.model.SeedModels.AssetRow;
import com.trendee.workbench.model.SeedModels.CollectionRecordRow;
import com.trendee.workbench.model.SeedModels.ExpectedTaskRow;
import com.trendee.workbench.model.SeedModels.RecoveryFixtureRow;
import com.trendee.workbench.model.SeedModels.TaskAttemptRow;
import com.trendee.workbench.model.TaskEvaluation;
import com.trendee.workbench.mapper.InspectionMapper;
import com.trendee.workbench.mapper.JobMapper;
import com.trendee.workbench.mapper.TaskMutationMapper;
import com.trendee.workbench.service.TaskFactService.TaskFactIndex;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;

/**
 * 异常恢复服务：从 recovery_fixtures 读取离线回答，模拟一次补采 + 分析 + 落库的完整流程。
 * 状态落库：analysis_jobs 记录异步阶段，recovery_actions 记录 before/after 快照与最终结果。
 */
@Service
public class RecoveryService {

    private static final Logger log = LoggerFactory.getLogger(RecoveryService.class);
    private static final int MAX_ERROR_LENGTH = 1000;
    private static final String ACTION_TYPE = "RECOLLECT_AND_REANALYZE";

    private final JobMapper jobMapper;
    private final InspectionMapper inspectionMapper;
    private final TaskMutationMapper taskMutationMapper;
    private final TaskFactService taskFactService;
    private final AnalysisResultWriter analysisResultWriter;
    private final ViewMapper viewMapper;
    private final ThreadPoolTaskExecutor analysisExecutor;
    private final Object jobCreationLock = new Object();

    public RecoveryService(
            JobMapper jobMapper,
            InspectionMapper inspectionMapper,
            TaskMutationMapper taskMutationMapper,
            TaskFactService taskFactService,
            AnalysisResultWriter analysisResultWriter,
            ViewMapper viewMapper,
            @Qualifier(AsyncConfig.ANALYSIS_EXECUTOR) ThreadPoolTaskExecutor analysisExecutor) {
        this.jobMapper = jobMapper;
        this.inspectionMapper = inspectionMapper;
        this.taskMutationMapper = taskMutationMapper;
        this.taskFactService = taskFactService;
        this.analysisResultWriter = analysisResultWriter;
        this.viewMapper = viewMapper;
        this.analysisExecutor = analysisExecutor;
    }

    /**
     * 提交恢复任务。幂等保护：
     * 1) 相同 Idempotency-Key 返回原 job/action；
     * 2) 同 task 已有活跃恢复 job 返回原 job；
     * 3) 任务已有效完成且存在历史恢复动作时直接返回原动作，不再新增 attempt。
     * 恢复前会生成 before 状态快照，任务必须存在 recovery_fixtures 输入。
     */
    public RecoveryStartResponse startRecovery(String taskKey, String rawAnomalyId, String rawRequestId) {
        synchronized (jobCreationLock) {
            String requestId = normalizeRequestId(rawRequestId);
            // 1. 幂等键重放：同 key 且同 task 时直接返回原 job/action
            if (requestId != null) {
                Optional<AnalysisJobRow> existingByRequest = jobMapper.findByRequestId(requestId);
                if (existingByRequest.isPresent()) {
                    AnalysisJobRow existing = existingByRequest.get();
                    if (!taskKey.equals(existing.taskKey())) {
                        throw new BadRequestException("该 Idempotency-Key 已被其他任务使用");
                    }
                    RecoveryActionRow action = jobMapper.findRecoveryActionByJob(existing.jobId()).orElse(null);
                    return new RecoveryStartResponse(
                            action == null ? null : action.actionId(),
                            existing.jobId(),
                            taskKey,
                            existing.status(),
                            existing.mode(),
                            true);
                }
            }

            // 2. 加载任务评估与 recovery_fixture，缺失输入则拒绝恢复
            TaskFactIndex index = taskFactService.loadIndex();
            TaskEvaluation evaluation = taskFactService.requireEvaluation(taskKey, index);
            RecoveryFixtureRow fixture = index.recoveryByTask().get(taskKey);
            if (fixture == null) {
                throw new BadRequestException("该任务没有可用的离线补采数据（recovery_fixture）：" + taskKey);
            }

            // 3. 同一 task 已有活跃恢复 job 时返回原 job
            Optional<AnalysisJobRow> activeJob = jobMapper.findActiveRecoveryJob(taskKey);
            if (activeJob.isPresent()) {
                AnalysisJobRow job = activeJob.get();
                RecoveryActionRow action = jobMapper.findRecoveryActionByJob(job.jobId()).orElse(null);
                return new RecoveryStartResponse(
                        action == null ? null : action.actionId(),
                        job.jobId(),
                        taskKey,
                        job.status(),
                        job.mode(),
                        true);
            }

            // 4. 任务已有效完成：有历史恢复动作则返回原记录，否则提示无需恢复
            if (evaluation.validCompleted()) {
                Optional<RecoveryActionRow> latestAction = jobMapper.findRecoveryActionsByTask(taskKey).stream().findFirst();
                if (latestAction.isPresent()) {
                    RecoveryActionRow action = latestAction.get();
                    AnalysisJobRow job = jobMapper.findJob(action.jobId()).orElse(null);
                    if (job != null) {
                        return new RecoveryStartResponse(action.actionId(), job.jobId(), taskKey,
                                job.status(), job.mode(), true);
                    }
                }
                throw new BadRequestException("任务已是有效完成状态，无需重复恢复：" + taskKey);
            }

            // 5. 生成 before 快照，创建 QUEUED job 与 recovery_action 并提交线程池异步执行
            String anomalyId = resolveAnomalyId(taskKey, rawAnomalyId);
            String now = TimeUtil.now();
            String jobId = newJobId();
            String actionId = newActionId();
            AnalysisMode mode = analysisResultWriter.analyzer().mode();

            String beforeStateJson = viewMapper.writeJson(taskFactService.snapshot(evaluation));
            AnalysisJobRow job = new AnalysisJobRow(
                    jobId,
                    JobType.RECOVERY.name(),
                    taskKey,
                    null,
                    requestId,
                    JobStatus.QUEUED.name(),
                    mode.name(),
                    null,
                    null,
                    now,
                    null,
                    null);
            RecoveryActionRow action = new RecoveryActionRow(
                    actionId,
                    jobId,
                    anomalyId,
                    taskKey,
                    ACTION_TYPE,
                    JobStatus.QUEUED.name(),
                    beforeStateJson,
                    "{}",
                    null,
                    now,
                    null);
            jobMapper.insertJob(job);
            jobMapper.insertRecoveryAction(action);
            analysisExecutor.execute(() -> runRecoveryJob(jobId, actionId, taskKey, fixture));
            return new RecoveryStartResponse(actionId, jobId, taskKey, JobStatus.QUEUED.name(),
                    mode.name(), false);
        }
    }

    /** 查询恢复动作前后状态快照，action 不存在返回 404。 */
    public RecoveryActionView getAction(String actionId) {
        RecoveryActionRow action = jobMapper.findRecoveryAction(actionId)
                .orElseThrow(() -> new NotFoundException("恢复动作不存在：" + actionId));
        return viewMapper.recoveryActionView(action);
    }

    /**
     * 异步补采/分析执行体：
     * attempt: queued → running → completed / (collection_failed|analysis_failed)；
     * 先插入 capture 再调用分析器，成功后写 after 快照并把最近巡检对应 OPEN 异常标记 RESOLVED。
     * 任一步失败都保留失败状态与错误信息，且不把恢复任务误标为成功。
     */
    private void runRecoveryJob(String jobId, String actionId, String taskKey, RecoveryFixtureRow fixture) {
        AtomicReference<String> attemptIdRef = new AtomicReference<>();
        String stage = "COLLECTION";
        try {
            // 1. CAS 抢占 job，并把恢复动作标记为 RUNNING
            int claimed = jobMapper.markJobRunning(jobId, TimeUtil.now());
            if (claimed == 0) {
                return;
            }
            jobMapper.markRecoveryActionRunning(actionId, "恢复已开始");
            log.info("恢复动作 {} 开始：taskKey={}，jobId={}", actionId, taskKey, jobId);

            // 2. 加载任务上下文，计算下一个 attempt_no/retry_count 并记录 queued → running
            TaskFactIndex index = taskFactService.loadIndex();
            ExpectedTaskRow task = index.expectedByKey().get(taskKey);
            if (task == null) {
                throw new AnalysisException("任务不存在：" + taskKey);
            }
            AssetRow asset = index.assetsById().get(task.assetId());

            int attemptNo = taskMutationMapper.nextAttemptNo(taskKey);
            int retryCount = taskMutationMapper.nextRetryCount(taskKey);
            String attemptId = newAttemptId();
            attemptIdRef.set(attemptId);
            String now = TimeUtil.now();
            TaskAttemptRow attempt = new TaskAttemptRow(
                    attemptId,
                    taskKey,
                    attemptNo,
                    "queued",
                    now,
                    null,
                    retryCount,
                    null,
                    "recovery-worker",
                    fixture.recoveryMode() == null ? "simulated_recollection" : fixture.recoveryMode());
            taskMutationMapper.insertAttempt(attempt);
            taskMutationMapper.updateAttemptState(attemptId, "running", null, null);

            CollectionRecordRow capture = new CollectionRecordRow(
                    newCaptureId(),
                    taskKey,
                    task.assetId(),
                    task.platform(),
                    task.businessDate(),
                    task.intentId(),
                    task.question(),
                    fixture.rawAnswer(),
                    fixture.sourceUrl(),
                    "offline_recovery",
                    now,
                    200,
                    true);
            // 3. 写入离线补采记录，然后进入分析阶段
            taskMutationMapper.insertCapture(capture);
            stage = "ANALYSIS";

            AnalysisInput input = new AnalysisInput(
                    taskKey,
                    asset == null ? task.assetId() : asset.assetName(),
                    asset == null ? null : asset.brandName(),
                    task.question(),
                    capture.rawAnswer(),
                    capture.sourceUrl());
            // 4. 调用分析器、校验证据并写入新结果版本
            String resultId = analysisResultWriter.analyzeAndPersist(input, capture);

            // 5. 成功：attempt→completed、job→SUCCEEDED、写 after 快照并解决最近巡检异常
            String finishedAt = TimeUtil.now();
            taskMutationMapper.updateAttemptState(attemptId, "completed", finishedAt, null);
            jobMapper.markJobSucceeded(jobId, resultId, finishedAt);
            String afterStateJson = afterSnapshotJson(taskKey);
            jobMapper.finishRecoveryAction(actionId, JobStatus.SUCCEEDED.name(), afterStateJson,
                    "恢复成功", finishedAt);
            inspectionMapper.resolveOpenAnomaliesForLatestRun(taskKey, actionId, finishedAt);
            log.info("恢复动作 {} 成功：taskKey={}，resultId={}", actionId, taskKey, resultId);
        } catch (Exception ex) {
            // 6. 失败：按阶段把 attempt 标记为 collection_failed/analysis_failed，并持久化 FAILED 与 after 快照
            String stageLabel = "COLLECTION".equals(stage) ? "采集" : "分析";
            log.warn("恢复任务 {} 在{}阶段失败：{}", jobId, stageLabel, ex.getMessage(), ex);
            String now = TimeUtil.now();
            String message = truncate(ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage());
            String attemptId = attemptIdRef.get();
            if (attemptId != null) {
                try {
                    String failedState = "COLLECTION".equals(stage) ? "collection_failed" : "analysis_failed";
                    String errorCode = "COLLECTION".equals(stage)
                            ? "RECOVERY_COLLECTION_FAILED"
                            : "RECOVERY_ANALYSIS_FAILED";
                    taskMutationMapper.updateAttemptState(attemptId, failedState, now, errorCode);
                } catch (Exception updateEx) {
                    log.error("恢复失败后更新 attempt {} 状态失败", attemptId, updateEx);
                }
            }
            try {
                jobMapper.markJobFailed(jobId, message, now);
                String afterStateJson = afterSnapshotJson(taskKey);
                jobMapper.finishRecoveryAction(actionId, JobStatus.FAILED.name(), afterStateJson,
                        message, now);
            } catch (Exception updateEx) {
                log.error("持久化恢复任务 {} 的失败状态失败", jobId, updateEx);
            }
        }
    }

    private String afterSnapshotJson(String taskKey) {
        try {
            TaskFactIndex index = taskFactService.loadIndex();
            TaskEvaluation evaluation = taskFactService.requireEvaluation(taskKey, index);
            Map<String, Object> snapshot = taskFactService.snapshot(evaluation);
            return viewMapper.writeJson(snapshot);
        } catch (RuntimeException ex) {
            log.warn("计算任务 {} 的恢复后状态快照失败：{}", taskKey, ex.getMessage());
            return "{}";
        }
    }

    private String resolveAnomalyId(String taskKey, String rawAnomalyId) {
        if (rawAnomalyId != null && !rawAnomalyId.isBlank()) {
            String anomalyId = rawAnomalyId.trim();
            InspectionAnomalyRow anomaly = inspectionMapper.findAnomaly(anomalyId)
                    .orElseThrow(() -> new NotFoundException("异常不存在：" + anomalyId));
            if (anomaly.taskKey() == null || !anomaly.taskKey().equals(taskKey)) {
                throw new BadRequestException("该异常不属于任务：" + taskKey);
            }
            return anomalyId;
        }
        return inspectionMapper.findOpenAnomalyForLatestRun(taskKey)
                .map(InspectionAnomalyRow::anomalyId)
                .orElse(null);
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

    private static String newActionId() {
        return "ACT-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase(Locale.ROOT);
    }

    private static String newAttemptId() {
        return "ATT-R-" + UUID.randomUUID().toString().substring(0, 10).toUpperCase(Locale.ROOT);
    }

    private static String newCaptureId() {
        return "CAP-R-" + UUID.randomUUID().toString().substring(0, 10).toUpperCase(Locale.ROOT);
    }

    private static String truncate(String message) {
        return message.length() <= MAX_ERROR_LENGTH ? message : message.substring(0, MAX_ERROR_LENGTH);
    }
}
