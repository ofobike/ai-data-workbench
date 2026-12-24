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

// 巡检只读任务事实并生成异常记录，不改任务本身；恢复后由 RecoveryService 回写 RESOLVED。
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

    // asOf 不传用当前时间；anomalyCount 含 SUPERSEDED，OPEN 异常任务数只算仍生效的。
    public InspectionRunView run(String rawAsOf) {
        // 1. 解析 asOf 并加载事实
        LocalDateTime asOf = parseAsOf(rawAsOf);
        String startedAt = TimeUtil.now();
        String asOfText = TimeUtil.format(asOf);
        TaskFactIndex index = taskFactService.loadIndex();
        if (index.tasks().isEmpty()) {
            throw new BadRequestException("尚未加载应有任务，请先导入种子数据");
        }
        List<TaskEvaluation> evaluations = taskFactService.evaluateAll(index);
        // 2. 跑规则引擎
        List<AnomalyCandidate> candidates = anomalyDetector.detectAll(
                evaluations, index.snapshots(), index.capturesById(), asOf);

        // 3. 汇总计数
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

        // 4. 组装要落库的异常行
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

        // 5. 拼 summary JSON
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

        // 6. 同一事务写 run + 异常明细，避免出现半条巡检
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
