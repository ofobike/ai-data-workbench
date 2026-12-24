package com.trendee.workbench.service;

import com.trendee.workbench.util.TimeUtil;
import com.trendee.workbench.model.AnomalyCandidate;
import com.trendee.workbench.model.AnomalyType;
import com.trendee.workbench.model.SeedModels.AnalysisResultRow;
import com.trendee.workbench.model.SeedModels.CollectionRecordRow;
import com.trendee.workbench.model.SeedModels.MetricSnapshotRow;
import com.trendee.workbench.model.SeedModels.TaskAttemptRow;
import com.trendee.workbench.model.TaskEvaluation;
import com.trendee.workbench.model.ValidationResult;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

// 巡检规则都写在这里，不调模型；有效完成和证据校验直接用 TaskFactService/EvidenceValidator。
@Component
public class AnomalyDetector {

    private static final double RATE_EPSILON = 1e-4;

    private final EvidenceValidator evidenceValidator;

    public AnomalyDetector(EvidenceValidator evidenceValidator) {
        this.evidenceValidator = evidenceValidator;
    }

    // 一次巡检产出任务级、结果级和聚合快照级全部异常。
    public List<AnomalyCandidate> detectAll(
            List<TaskEvaluation> evaluations,
            List<MetricSnapshotRow> snapshots,
            Map<String, CollectionRecordRow> capturesById,
            LocalDateTime asOf) {
        List<AnomalyCandidate> anomalies = new ArrayList<>();
        for (TaskEvaluation evaluation : evaluations) {
            anomalies.addAll(detectTaskAnomalies(evaluation, capturesById, asOf));
        }
        anomalies.addAll(detectAggregateAnomalies(evaluations, snapshots));
        return anomalies;
    }

    // running/queued 只有过了 analysis_due_at 才报 stale；旧版本结果的问题标 SUPERSEDED。
    public List<AnomalyCandidate> detectTaskAnomalies(
            TaskEvaluation evaluation,
            Map<String, CollectionRecordRow> capturesById,
            LocalDateTime asOf) {
        List<AnomalyCandidate> anomalies = new ArrayList<>();
        String taskKey = evaluation.task().taskKey();
        TaskAttemptRow latestAttempt = evaluation.latestAttempt();

        // 1. 没有任何 attempt -> missing_task
        if (evaluation.attempts().isEmpty()) {
            Map<String, Object> details = new LinkedHashMap<>();
            details.put("analysisDueAt", evaluation.task().analysisDueAt());
            details.put("reason", "没有任何执行尝试");
            anomalies.add(AnomalyCandidate.open(taskKey, null, null, AnomalyType.MISSING_TASK, details));
        }

        // 2. 看最新 attempt 的状态
        if (latestAttempt != null) {
            String state = latestAttempt.state();
            Map<String, Object> attemptDetails = new LinkedHashMap<>();
            attemptDetails.put("latestAttemptId", latestAttempt.attemptId());
            attemptDetails.put("attemptNo", latestAttempt.attemptNo());
            attemptDetails.put("state", state);
            attemptDetails.put("errorCode", latestAttempt.errorCode());
            attemptDetails.put("queuedAt", latestAttempt.queuedAt());
            attemptDetails.put("finishedAt", latestAttempt.finishedAt());

            if ("collection_failed".equals(state)) {
                anomalies.add(AnomalyCandidate.open(taskKey, null, null, AnomalyType.COLLECTION_FAILED, attemptDetails));
            } else if ("analysis_failed".equals(state)) {
                anomalies.add(AnomalyCandidate.open(taskKey, null, null, AnomalyType.ANALYSIS_FAILED, attemptDetails));
            } else if ("running".equals(state) || "queued".equals(state)) {
                LocalDateTime due = safeParse(evaluation.task().analysisDueAt());
                boolean overdue = due != null && asOf.isAfter(due);
                if (overdue) {
                    Map<String, Object> staleDetails = new LinkedHashMap<>(attemptDetails);
                    staleDetails.put("analysisDueAt", evaluation.task().analysisDueAt());
                    staleDetails.put("asOf", TimeUtil.format(asOf));
                    staleDetails.put("reason", "已超过 analysis_due_at 交付时间");
                    AnomalyType type = "running".equals(state) ? AnomalyType.RUNNING_STALE : AnomalyType.QUEUED_STALE;
                    anomalies.add(AnomalyCandidate.open(taskKey, null, null, type, staleDetails));
                }
            } else if ("completed".equals(state)) {
                if (evaluation.latestCapture() == null || evaluation.latestAnalysis() == null) {
                    Map<String, Object> details = new LinkedHashMap<>(attemptDetails);
                    details.put("captureExists", evaluation.latestCapture() != null);
                    details.put("analysisExists", evaluation.latestAnalysis() != null);
                    details.put("reason", evaluation.latestCapture() == null
                            ? "执行已完成但没有采集记录"
                            : "执行已完成但没有分析结果");
                    anomalies.add(AnomalyCandidate.open(taskKey, null, null, AnomalyType.COMPLETED_WITHOUT_RESULT, details));
                }
            }
        }

        // 3. 重复投递/并发尝试；补采重试的多次 attempt 不算
        if (hasDuplicateAttemptSignal(evaluation.attempts())) {
            Map<String, Object> details = new LinkedHashMap<>();
            details.put("attemptCount", evaluation.attempts().size());
            details.put("attemptIds", evaluation.attempts().stream().map(TaskAttemptRow::attemptId).toList());
            details.put("states", evaluation.attempts().stream().map(TaskAttemptRow::state).toList());
            details.put("errorCodes", evaluation.attempts().stream().map(TaskAttemptRow::errorCode).toList());
            details.put("reason", "存在重复投递、并发执行或多个活跃尝试");
            anomalies.add(AnomalyCandidate.open(taskKey, null, null, AnomalyType.DUPLICATE_ATTEMPT, details));
        }

        // 4. 每个 analysis 版本都校验证据和引用
        AnalysisResultRow latestAnalysis = evaluation.latestAnalysis();
        for (AnalysisResultRow result : evaluation.analyses()) {
            CollectionRecordRow capture = capturesById.get(result.captureId());
            ValidationResult validation = evidenceValidator.validate(result, capture);
            boolean superseded = latestAnalysis != null
                    && result.resultVersion() != null
                    && latestAnalysis.resultVersion() != null
                    && result.resultVersion() < latestAnalysis.resultVersion();

            if (!validation.evidenceValid()) {
                Map<String, Object> details = new LinkedHashMap<>();
                details.put("resultId", result.resultId());
                details.put("resultVersion", result.resultVersion());
                details.put("captureId", result.captureId());
                details.put("evidenceText", result.evidenceText());
                details.put("issues", validation.issues());
                details.put("supersededBy", superseded ? latestAnalysis.resultId() : null);
                AnomalyCandidate candidate = superseded
                        ? AnomalyCandidate.superseded(taskKey, result.captureId(), result.resultId(),
                                AnomalyType.INVALID_EVIDENCE, details)
                        : AnomalyCandidate.open(taskKey, result.captureId(), result.resultId(),
                                AnomalyType.INVALID_EVIDENCE, details);
                anomalies.add(candidate);
            }
            if (!validation.citationValid()) {
                Map<String, Object> details = new LinkedHashMap<>();
                details.put("resultId", result.resultId());
                details.put("resultVersion", result.resultVersion());
                details.put("captureId", result.captureId());
                details.put("citationUrls", result.citationUrls());
                details.put("sourceUrl", capture == null ? null : capture.sourceUrl());
                details.put("issues", validation.issues());
                details.put("supersededBy", superseded ? latestAnalysis.resultId() : null);
                AnomalyCandidate candidate = superseded
                        ? AnomalyCandidate.superseded(taskKey, result.captureId(), result.resultId(),
                                AnomalyType.UNSUPPORTED_CITATION, details)
                        : AnomalyCandidate.open(taskKey, result.captureId(), result.resultId(),
                                AnomalyType.UNSUPPORTED_CITATION, details);
                anomalies.add(candidate);
            }
        }
        return anomalies;
    }

    // 按 (brand_id, platform, business_date) 从明细重算，和 metric_snapshots 对账。
    public List<AnomalyCandidate> detectAggregateAnomalies(List<TaskEvaluation> evaluations, List<MetricSnapshotRow> snapshots) {
        // 1. 按快照维度给任务分组
        Map<Dimension, List<TaskEvaluation>> grouped = new LinkedHashMap<>();
        for (TaskEvaluation evaluation : evaluations) {
            Dimension dimension = new Dimension(evaluation.task().brandId(), evaluation.task().platform(),
                    evaluation.task().businessDate());
            grouped.computeIfAbsent(dimension, key -> new ArrayList<>()).add(evaluation);
        }

        // 2. 重算应有的 expected/valid/mentionRate
        List<AnomalyCandidate> anomalies = new ArrayList<>();
        for (MetricSnapshotRow snapshot : snapshots) {
            Dimension dimension = new Dimension(snapshot.brandId(), snapshot.platform(), snapshot.businessDate());
            List<TaskEvaluation> group = grouped.getOrDefault(dimension, List.of());
            int actualExpected = group.size();
            int actualCompleted = (int) group.stream().filter(TaskEvaluation::validCompleted).count();
            int actualMentioned = (int) group.stream().filter(TaskEvaluation::mentioned).count();
            Double actualRate = actualCompleted == 0 ? null : round4((double) actualMentioned / actualCompleted);

            boolean expectedMismatch = snapshot.expectedTasks() == null || snapshot.expectedTasks() != actualExpected;
            boolean completedMismatch = snapshot.reportedCompleted() == null || snapshot.reportedCompleted() != actualCompleted;
            boolean rateMismatch = !ratesEqual(snapshot.reportedMentionRate(), actualRate);

            // 3. 任一指标对不上就记异常，details 里放上报值和实际值
            if (expectedMismatch || completedMismatch || rateMismatch) {
                Map<String, Object> details = new LinkedHashMap<>();
                details.put("brandId", snapshot.brandId());
                details.put("platform", snapshot.platform());
                details.put("businessDate", snapshot.businessDate());
                details.put("generatedAt", snapshot.generatedAt());
                details.put("reportedExpectedTasks", snapshot.expectedTasks());
                details.put("actualExpectedTasks", actualExpected);
                details.put("reportedCompleted", snapshot.reportedCompleted());
                details.put("actualCompleted", actualCompleted);
                details.put("reportedMentionRate", snapshot.reportedMentionRate());
                details.put("actualMentionRate", actualRate);
                details.put("actualMentioned", actualMentioned);
                List<String> mismatches = new ArrayList<>();
                if (expectedMismatch) {
                    mismatches.add("expected_tasks");
                }
                if (completedMismatch) {
                    mismatches.add("reported_completed");
                }
                if (rateMismatch) {
                    mismatches.add("reported_mention_rate");
                }
                details.put("mismatches", mismatches);
                anomalies.add(AnomalyCandidate.open(null, null, null, AnomalyType.AGGREGATE_INCONSISTENCY, details));
            }
        }
        return anomalies;
    }

    // 补采重试也会产生多条 attempt，不能只看数量；只有重复投递/并发错误码或多个活跃 attempt 才算。
    private static boolean hasDuplicateAttemptSignal(List<TaskAttemptRow> attempts) {
        if (attempts.size() <= 1) {
            return false;
        }
        long activeAttempts = attempts.stream()
                .filter(attempt -> "running".equals(attempt.state()) || "queued".equals(attempt.state()))
                .count();
        boolean replayOrConcurrent = attempts.stream().anyMatch(attempt ->
                "REPLAY_DUPLICATE".equals(attempt.errorCode()) || "CONCURRENT_ATTEMPT".equals(attempt.errorCode()));
        return replayOrConcurrent || activeAttempts > 1;
    }

    private static boolean ratesEqual(Double reported, Double actual) {
        if (reported == null || actual == null) {
            return reported == null && actual == null;
        }
        return Math.abs(reported - actual) <= RATE_EPSILON;
    }

    private static double round4(double value) {
        return Math.round(value * 10000d) / 10000d;
    }

    private static LocalDateTime safeParse(String value) {
        try {
            return TimeUtil.parseOrNull(value);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private record Dimension(String brandId, String platform, String businessDate) {
    }
}
