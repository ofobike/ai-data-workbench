package com.trendee.workbench.model;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import java.util.List;

// seed_all.json 的行模型，字段与 JSON snake_case 一一对应，仅用于导入和查询。
public final class SeedModels {

    private SeedModels() {
    }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record SeedData(
            List<ConnectorRow> connectors,
            List<AssetRow> assets,
            List<IntentRow> intents,
            List<ExpectedTaskRow> expectedTasks,
            List<TaskAttemptRow> taskAttempts,
            List<CollectionRecordRow> collectionRecords,
            List<AnalysisResultRow> analysisResults,
            List<MetricSnapshotRow> metricSnapshots,
            List<RecoveryFixtureRow> recoveryFixtures) {
    }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record ConnectorRow(
            String connectorId,
            String platform,
            String connectorType,
            String collectionMode,
            String endpoint,
            String authMode,
            Integer rateLimitPerMinute,
            Boolean enabled,
            String note) {
    }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record AssetRow(
            String assetId,
            String assetType,
            String assetName,
            String brandId,
            String brandName,
            String industry,
            String officialDomain,
            String referenceClaim,
            Boolean active,
            String tenantId) {
    }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record IntentRow(
            String intentId,
            String assetId,
            String intentType,
            String question,
            String scenario,
            String language) {
    }

    // task_key = asset_id|platform|business_date。
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record ExpectedTaskRow(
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

    // 同一 task_key 可以有多次 attempt，attempt_id 是行主键，attempt_no 才用于判断第几次。
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record TaskAttemptRow(
            String attemptId,
            String taskKey,
            Integer attemptNo,
            String state,
            String queuedAt,
            String finishedAt,
            Integer retryCount,
            String errorCode,
            String workerId,
            String sourceMode) {
    }

    // raw_answer 是证据校验的原文来源。
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record CollectionRecordRow(
            String captureId,
            String taskKey,
            String assetId,
            String platform,
            String businessDate,
            String intentId,
            String question,
            String rawAnswer,
            String sourceUrl,
            String sourceKind,
            String capturedAt,
            Integer httpStatus,
            Boolean payloadValid) {
    }

    // (task_key, result_version) 唯一，最新版本才参与有效完成判定。
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record AnalysisResultRow(
            String resultId,
            String taskKey,
            String captureId,
            String modelMode,
            String modelName,
            Boolean brandMentioned,
            Boolean recommended,
            String sentiment,
            List<String> citationUrls,
            String evidenceText,
            String summary,
            List<String> riskFlags,
            String analyzedAt,
            Integer resultVersion) {
    }

    // reported_mention_rate 在种子 JSON 里可能是空字符串，由自定义 Deserializer 转成 null。
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record MetricSnapshotRow(
            String brandId,
            String platform,
            String businessDate,
            Integer expectedTasks,
            Integer reportedCompleted,
            @JsonDeserialize(using = FlexibleDoubleDeserializer.class) Double reportedMentionRate,
            String generatedAt) {
    }

    // 离线补采用的模拟回答，不是真实平台数据。
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record RecoveryFixtureRow(
            String taskKey,
            String recoveryMode,
            String rawAnswer,
            String sourceUrl,
            Boolean expectedMentioned,
            String notes) {
    }
}
