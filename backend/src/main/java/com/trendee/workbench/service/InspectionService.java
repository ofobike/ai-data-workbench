package com.trendee.workbench.service;

import com.trendee.workbench.exception.BadRequestException;
import com.trendee.workbench.exception.NotFoundException;
import com.trendee.workbench.util.TimeUtil;
import com.trendee.workbench.dto.ApiDtos.InspectionRunView;
import com.trendee.workbench.model.AnomalyCandidate;
import com.trendee.workbench.model.AnomalyStatus;
import com.trendee.workbench.model.InspectionAnomalyRow;
import com.trendee.workbench.model.InspectionRunRow;
import com.trendee.workbench.model.TaskEvaluation;
import com.trendee.workbench.mapper.InspectionMapper;
import com.trendee.workbench.service.TaskFactService.TaskFactIndex;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 巡检服务：加载全部任务事实 → 运行 AnomalyDetector → 在单事务中持久化 run 与异常明细。
 * 巡检不会修改任务本身状态，只产出可追溯的异常发现；恢复操作负责后续修复并回写 RESOLVED。
 */
@Service
public class InspectionService {

    private final TaskFactService taskFactService;
    private final AnomalyDetector anomalyDetector;
    private final InspectionMapper inspectionMapper;
    private final ViewMapper viewMapper;
    private final TransactionTemplate transactionTemplate;

    public InspectionService(TaskFactService taskFactService, AnomalyDetector anomalyDetector,
            InspectionMapper inspectionMapper, ViewMapper viewMapper,
            PlatformTransactionManager transactionManager) {
        this.taskFactService = taskFactService;
        this.anomalyDetector = anomalyDetector;
        this.inspectionMapper = inspectionMapper;
        this.viewMapper = viewMapper;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    /**
     * 运行一次巡检。
     * - asOf 控制超时判定基准时间，默认当前时间；
     * - anomalyCount 为全部发现数（含 SUPERSEDED），countsByTypeOpen 仅统计仍生效的异常；
     * - anomalyTaskCount 为存在 OPEN 异常的任务去重数。
     */
    public InspectionRunView run(String rawAsOf) {
        // 1. 解析 asOf 基准时间并加载全部任务事实
        LocalDateTime asOf = parseAsOf(rawAsOf);
        String startedAt = TimeUtil.now();
        String asOfText = TimeUtil.format(asOf);
        TaskFactIndex index = taskFactService.loadIndex();
        if (index.tasks().isEmpty()) {
            throw new BadRequestException("尚未加载应有任务，请先导入种子数据");
        }
        List<TaskEvaluation> evaluations = taskFactService.evaluateAll(index);
        // 2. 运行规则引擎检测任务级、结果级与聚合快照级异常
        List<AnomalyCandidate> candidates = anomalyDetector.detectAll(
                evaluations, index.snapshots(), index.capturesById(), asOf);

        // 3. 汇总有效完成数、OPEN 异常去重任务数与分类计数
        int validCompleted = (int) evaluations.stream().filter(TaskEvaluation::validCompleted).count();
        Set<String> openAnomalyTasks = new LinkedHashSet<>();
        Map<String, Integer> countsByType = new LinkedHashMap<>();
        Map<String, Integer> countsByTypeOpen = new LinkedHashMap<>();
        Map<String, Integer> countsByStatus = new LinkedHashMap<>();
        for (AnomalyCandidate candidate : candidates) {
            countsByType.merge(candidate.type().code(), 1, Integer::sum);
            countsByStatus.merge(candidate.status(), 1, Integer::sum);
            if (AnomalyStatus.OPEN.name().equals(candidate.status())) {
                countsByTypeOpen.merge(candidate.type().code(), 1, Integer::sum);
                if (candidate.taskKey() != null) {
                    openAnomalyTasks.add(candidate.taskKey());
                }
            }
        }

        // 4. 构造待持久化的异常明细行（OPEN/SUPERSEDED 状态原样保留）
        String runId = newRunId();
        List<InspectionAnomalyRow> anomalyRows = new ArrayList<>();
        for (AnomalyCandidate candidate : candidates) {
            anomalyRows.add(new InspectionAnomalyRow(
                    newAnomalyId(),
                    runId,
                    candidate.taskKey(),
                    candidate.captureId(),
                    candidate.resultId(),
                    candidate.type().code(),
                    candidate.severity(),
                    candidate.status(),
                    viewMapper.writeJson(candidate.details()),
                    startedAt,
                    null,
                    null));
        }

        // 5. 组装批次摘要 JSON（包含异常类型/状态分布与 asOf）
        String finishedAt = TimeUtil.now();
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("anomalyTaskCount", openAnomalyTasks.size());
        summary.put("countsByType", countsByType);
        summary.put("countsByTypeOpen", countsByTypeOpen);
        summary.put("countsByStatus", countsByStatus);
        summary.put("asOf", asOfText);
        String summaryJson = viewMapper.writeJson(summary);

        InspectionRunRow runRow = new InspectionRunRow(
                runId,
                startedAt,
                finishedAt,
                asOfText,
                "COMPLETED",
                evaluations.size(),
                validCompleted,
                candidates.size(),
                summaryJson);

        // 6. 单事务写入巡检批次、异常明细并回写最终统计，保证批次数据完整
        transactionTemplate.executeWithoutResult(status -> {
            inspectionMapper.insertRun(new InspectionRunRow(
                    runId, startedAt, null, asOfText, "RUNNING", 0, 0, 0, "{}"));
            for (InspectionAnomalyRow anomalyRow : anomalyRows) {
                inspectionMapper.insertAnomaly(anomalyRow);
            }
            inspectionMapper.finishRun(runId, finishedAt, evaluations.size(), validCompleted,
                    candidates.size(), summaryJson);
        });

        return viewMapper.runView(runRow, anomalyRows);
    }

    public InspectionRunView latest() {
        InspectionRunRow run = inspectionMapper.findLatestRun()
                .orElseThrow(() -> new NotFoundException("尚未执行过巡检"));
        return withAnomalies(run);
    }

    public InspectionRunView get(String runId) {
        InspectionRunRow run = inspectionMapper.findRun(runId)
                .orElseThrow(() -> new NotFoundException("巡检批次不存在：" + runId));
        return withAnomalies(run);
    }

    private InspectionRunView withAnomalies(InspectionRunRow run) {
        return viewMapper.runView(run, inspectionMapper.findAnomaliesByRun(run.runId()));
    }

    private LocalDateTime parseAsOf(String rawAsOf) {
        if (rawAsOf == null || rawAsOf.isBlank()) {
            return LocalDateTime.now();
        }
        try {
            return TimeUtil.parseOrNull(rawAsOf.trim());
        } catch (RuntimeException ex) {
            throw new BadRequestException("asOf 必须是 ISO 本地时间，例如 2026-10-13T12:00");
        }
    }

    private static String newRunId() {
        return "RUN-" + UUID.randomUUID().toString().substring(0, 10).toUpperCase(Locale.ROOT);
    }

    private static String newAnomalyId() {
        return "ANM-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase(Locale.ROOT);
    }
}
