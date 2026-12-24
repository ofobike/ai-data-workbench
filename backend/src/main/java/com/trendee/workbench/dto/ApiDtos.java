package com.trendee.workbench.dto;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.Map;

/**
 * REST API 的请求/响应 DTO 集合。字段统一使用 camelCase，与前端契约一致；
 * 数据库行模型（snake_case）在 Service 层转换为这些 DTO，不直接暴露给前端。
 */
public final class ApiDtos {

    private ApiDtos() {
    }

    /** 健康检查：含当前 profile、Mock/Live 模式与数据加载状态。 */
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

    /** 种子导入结果：各表行数、耗时与是否已加载。 */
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

    /** 筛选维度：品牌/资产用于级联筛选，平台与业务日期来自 expected_tasks。 */
    public record DimensionsView(
            List<AssetOption> brands,
            List<AssetOption> assets,
            List<String> platforms,
            List<String> dates) {
    }

    /** 按平台/品牌/日期分组的对比指标。 */
    public record BreakdownItem(
            String key,
            String label,
            long expectedTasks,
            long validCompleted,
            double completionRate,
            long mentionedCount,
            Double mentionRate) {
    }

    /**
     * 总览响应：validCompleted 为有效完成数，incompleteTasks = expectedTasks - validCompleted；
     * anomalyTasks 为存在 OPEN 异常的任务数（可与有效完成重叠，例如重复执行但结果有效）；
     * mentionRate = mentionedCount / validCompleted（分母为 0 时为 null）。
     */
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

    /** 通用分页结果。 */
    public record PageResult<T>(
            List<T> items,
            int page,
            int size,
            long total,
            int totalPages) {
    }

    /** 分析有效性校验视图：对应 EvidenceValidator 的四个判断与问题列表。 */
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

    /** 分析结果视图；superseded=true 表示已有更高 result_version 取代本条。 */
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

    /** 恢复输入摘要；available=false 表示该任务没有离线补采 fixture。 */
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

    /** 任务详情：聚合评估 + 原始数据 + 恢复记录 + 相关异步 job。 */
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

    /** 异步任务视图，mode 明确标识 MOCK / LIVE。 */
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

    /** 巡检结果：批次摘要 + 全部异常明细（含 OPEN / RESOLVED / SUPERSEDED）。 */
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

    /** 恢复动作视图：beforeState/afterState 为 JSON 快照。 */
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

    /** 任务列表行：最新 attempt 状态、尝试次数、失败码、有效完成标记与当前 OPEN 异常类型。 */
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
