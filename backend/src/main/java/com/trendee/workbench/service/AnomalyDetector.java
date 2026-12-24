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

/**
 * 巡检规则引擎：不调用大模型，全部用确定性规则识别 task 级、结果级与聚合快照级异常。
 * 有效完成与证据校验复用 TaskFactService / EvidenceValidator，避免巡检和总览口径不一致。
 */
@Component
public class AnomalyDetector {

    private static final double RATE_EPSILON = 1e-4;

    private final EvidenceValidator evidenceValidator;

    public AnomalyDetector(EvidenceValidator evidenceValidator) {
        this.evidenceValidator = evidenceValidator;
    }

    /** 一次巡检产出全部异常：任务/结果级 + 聚合快照级。 */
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

    /**
     * 检测单个任务相关异常：
     * 1) attempt 维度：缺失、collection_failed、analysis_failed、超时 stale、completed 无结果、重复/并发执行；
     * 2) analysis 结果维度：逐条校验证据与引用，旧版本违规标记 SUPERSEDED 以保留审计。
     * running/queued 只有超过 analysis_due_at 才判 stale，T+2 交付前不误报。
     */
    public List<AnomalyCandidate> detectTaskAnomalies(
            TaskEvaluation evaluation,
            Map<String, CollectionRecordRow> capturesById,
            LocalDateTime asOf) {
        List<AnomalyCandidate> anomalies = new ArrayList<>();
        String taskKey = evaluation.task().taskKey();
        TaskAttemptRow latestAttempt = evaluation.latestAttempt();

        // 1. attempt 维度：没有任何执行记录 → 缺失任务
        if (evaluation.attempts().isEmpty()) {
            Map<String, Object> details = new LinkedHashMap<>();
            details.put("analysisDueAt", evaluation.task().analysisDueAt());
            details.put("reason", "没有任何执行尝试");
            anomalies.add(AnomalyCandidate.open(taskKey, null, null, AnomalyType.MISSING_TASK, details));
        }

        // 2. 按最新 attempt 状态判断采集失败、分析失败、超时卡住、完成但无结果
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

        // 3. 重复执行/并发尝试检测（合法补采重试不会误报）
        if (hasDuplicateAttemptSignal(evaluation.attempts())) {
            Map<String, Object> details = new LinkedHashMap<>();
            details.put("attemptCount", evaluation.attempts().size());
            details.put("attemptIds", evaluation.attempts().stream().map(TaskAttemptRow::attemptId).toList());
            details.put("states", evaluation.attempts().stream().map(TaskAttemptRow::state).toList());
            details.put("errorCodes", evaluation.attempts().stream().map(TaskAttemptRow::errorCode).toList());
            details.put("reason", "存在重复投递、并发执行或多个活跃尝试");
            anomalies.add(AnomalyCandidate.open(taskKey, null, null, AnomalyType.DUPLICATE_ATTEMPT, details));
        }

        // 4. 结果维度：逐版本审计证据与引用；旧版本问题标记 SUPERSEDED 保留审计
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

    /**
     * 按 (brand_id, platform, business_date) 重算明细指标，与 metric_snapshots 对比：
     * expected_tasks、reported_completed、reported_mention_rate（分母为有效完成数）任一不一致即报异常。
     */
    public List<AnomalyCandidate> detectAggregateAnomalies(List<TaskEvaluation> evaluations, List<MetricSnapshotRow> snapshots) {
        // 1. 按 (brand_id, platform, business_date) 对任务评估分组
        Map<Dimension, List<TaskEvaluation>> grouped = new LinkedHashMap<>();
        for (TaskEvaluation evaluation : evaluations) {
            Dimension dimension = new Dimension(evaluation.task().brandId(), evaluation.task().platform(),
                    evaluation.task().businessDate());
            grouped.computeIfAbsent(dimension, key -> new ArrayList<>()).add(evaluation);
        }

        // 2. 逐条快照重算明细指标（应有数、有效完成数、提及率）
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

            // 3. 任意指标不一致时记录差异明细并生成聚合异常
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

    /**
     * 合法补采重试也会产生多条 attempt，因此不能仅凭数量 >1 判定重复执行；
     * 只有出现 REPLAY_DUPLICATE / CONCURRENT_ATTEMPT 或多个 active attempt 时才判 duplicate_attempt。
     */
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
