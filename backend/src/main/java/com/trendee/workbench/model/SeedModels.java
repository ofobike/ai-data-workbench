package com.trendee.workbench.model;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import java.util.List;

/**
 * 种子数据行模型，与 seed_all.json 的 snake_case 字段一一对应。
 * 这些 record 只用于导入/查询，不会直接作为 REST 响应（避免泄露 snake_case 与内部字段）。
 */
public final class SeedModels {

    private SeedModels() {
    }

    /** seed_all.json 顶层结构，包含 9 张种子表。 */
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

    /** 采集源配置；本题全部为 offline_fixture 离线回放。 */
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

    /** 监测资产：3 个品牌 + 9 个产品，品牌与产品通过 brand_id 关联。 */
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

    /** 用户意图：与资产关联的提问、场景和语言。 */
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record IntentRow(
            String intentId,
            String assetId,
            String intentType,
            String question,
            String scenario,
            String language) {
    }

    /** 应有任务：task_key = asset_id|platform|business_date，是业务唯一键。 */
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

    /** 执行尝试：attempt_id 是执行主键，同一 task_key 可以有多条 attempt_no。 */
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

    /** 原始回答采集记录：evidence_text 必须能从这里 raw_answer 中找到。 */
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

    /** 结构化分析结果：按 task_key + result_version 唯一，版本最大者才参与有效完成判定。 */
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

    /** 预置聚合快照；reported_mention_rate 在种子 JSON 中可能为空字符串，由 FlexibleDoubleDeserializer 处理。 */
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

    /** 离线补采输入：仅用于模拟恢复，不代表第三方平台真实结果。 */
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
