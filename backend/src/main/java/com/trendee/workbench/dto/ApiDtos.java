package com.trendee.workbench.dto;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.Map;

// REST API DTO，字段 camelCase；数据库行模型在 Service 层转换后再返回。
public final class ApiDtos {

    private ApiDtos() {
    }

    public record HealthView(
            String status,
            String database,
            boolean dataLoaded,
            long expectedTasks,
            int connectors,
            String analysisMode,
            String modelName,
            String seedPath,
            List<String> activeProfiles) {
    }

    public record ImportResult(
            String status,
            long durationMs,
            Map<String, Integer> tables,
            long expectedTasks,
            boolean dataLoaded) {
    }

    public record AssetOption(
            String assetId,
            String assetType,
            String assetName,
            String brandId,
            String brandName) {
    }

    public record DimensionsView(
            List<AssetOption> brands,
            List<AssetOption> assets,
            List<String> platforms,
            List<String> dates) {
    }

    public record BreakdownItem(
            String key,
            String label,
            long expectedTasks,
            long validCompleted,
            double completionRate,
            long mentionedCount,
            Double mentionRate) {
    }

    // 注意：anomalyTasks 是存在 OPEN 异常的任务数，可能和 validCompleted 重叠；
    // mentionRate = mentionedCount / validCompleted，validCompleted=0 时返回 null。
    public record OverviewResponse(
            long expectedTasks,
            long validCompleted,
            long incompleteTasks,
            long anomalyTasks,
            double completionRate,
            long mentionedCount,
            Double mentionRate,
            List<BreakdownItem> byPlatform,
            List<BreakdownItem> byBrand,
            List<BreakdownItem> byDate,
            Map<String, Long> anomalyBreakdown) {
    }

    public record PageResult<T>(
            List<T> items,
            int page,
            int size,
            long total,
            int totalPages) {
    }

    public record ValidationView(
            boolean captureValid,
            boolean evidenceValid,
            boolean citationValid,
            boolean validResult,
            List<String> issues) {
    }

    public record TaskAttemptView(
            String attemptId,
            String taskKey,
            int attemptNo,
            String state,
            String queuedAt,
            String finishedAt,
            int retryCount,
            String errorCode,
            String workerId,
            String sourceMode) {
    }

    public record CollectionRecordView(
            String captureId,
            String taskKey,
            String rawAnswer,
            String sourceUrl,
            String sourceKind,
            String capturedAt,
            Integer httpStatus,
            boolean payloadValid) {
    }

    // superseded 只表示已有更新的 result_version，历史版本仍保留用于审计。
    public record AnalysisResultView(
            String resultId,
            String taskKey,
            String captureId,
            String modelMode,
            String modelName,
            boolean brandMentioned,
            boolean recommended,
            String sentiment,
            List<String> citationUrls,
            String evidenceText,
            String summary,
            List<String> riskFlags,
            String analyzedAt,
            int resultVersion,
            boolean evidenceValid,
            boolean citationValid,
            boolean superseded,
            List<String> validationIssues) {
    }

    public record RecoveryFixtureView(
            String taskKey,
            String recoveryMode,
            String sourceUrl,
            Boolean expectedMentioned,
            String notes,
            boolean available,
            String rawAnswer) {
    }

    public record ExpectedTaskView(
            String taskKey,
            String assetId,
            String brandId,
            String tenantId,
            String intentId,
            String platform,
            String businessDate,
            String question,
            String analysisDueAt,
            String priority) {
    }

    public record AssetView(
            String assetId,
            String assetType,
            String assetName,
            String brandId,
            String brandName,
            String industry,
            String officialDomain,
            String referenceClaim,
            boolean active,
            String tenantId) {
    }

    public record IntentView(
            String intentId,
            String assetId,
            String intentType,
            String question,
            String scenario,
            String language) {
    }

    public record TaskDetailView(
            ExpectedTaskView expectedTask,
            AssetView asset,
            IntentView intent,
            ValidationView validity,
            int attemptCount,
            int captureCount,
            int analysisCount,
            List<String> anomalies,
            List<TaskAttemptView> attempts,
            List<CollectionRecordView> captures,
            List<AnalysisResultView> analysisResults,
            RecoveryFixtureView recoveryFixture,
            List<RecoveryActionView> recoveryActions,
            List<JobView> jobs) {
    }

    public record JobView(
            String jobId,
            String jobType,
            String taskKey,
            String captureId,
            String requestId,
            String status,
            String mode,
            String resultId,
            String errorMessage,
            String createdAt,
            String startedAt,
            String finishedAt) {
    }

    public record ReanalyzeResponse(
            JobView job,
            boolean reused) {
    }

    public record InspectionAnomalyView(
            String anomalyId,
            String runId,
            String taskKey,
            String captureId,
            String resultId,
            String anomalyType,
            String severity,
            String status,
            Map<String, Object> details,
            String detectedAt,
            String resolvedAt,
            String resolvedBy) {
    }

    public record InspectionRunView(
            String runId,
            String startedAt,
            String finishedAt,
            String asOf,
            String status,
            int expectedCount,
            int validCompletedCount,
            int anomalyCount,
            long anomalyTaskCount,
            Map<String, Object> summary,
            List<InspectionAnomalyView> anomalies) {
    }

    public record RecoveryActionView(
            String actionId,
            String jobId,
            String anomalyId,
            String taskKey,
            String actionType,
            String status,
            JsonNode beforeState,
            JsonNode afterState,
            String message,
            String createdAt,
            String finishedAt) {
    }

    public record RecoveryStartResponse(
            String actionId,
            String jobId,
            String taskKey,
            String status,
            String mode,
            boolean reused) {
    }

    public record TaskSummary(
            String taskKey,
            String assetId,
            String assetName,
            String brandId,
            String brandName,
            String platform,
            String businessDate,
            String intentId,
            String intentType,
            String question,
            String analysisDueAt,
            String priority,
            String latestAttemptState,
            Integer latestAttemptNo,
            int attemptCount,
            String latestErrorCode,
            String latestFinishedAt,
            int captureCount,
            int analysisCount,
            boolean validCompleted,
            boolean mentioned,
            List<String> anomalies) {
    }
}
