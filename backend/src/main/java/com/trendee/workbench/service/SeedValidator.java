package com.trendee.workbench.service;

import com.trendee.workbench.exception.BadRequestException;
import com.trendee.workbench.model.SeedModels.AnalysisResultRow;
import com.trendee.workbench.model.SeedModels.AssetRow;
import com.trendee.workbench.model.SeedModels.CollectionRecordRow;
import com.trendee.workbench.model.SeedModels.ConnectorRow;
import com.trendee.workbench.model.SeedModels.ExpectedTaskRow;
import com.trendee.workbench.model.SeedModels.IntentRow;
import com.trendee.workbench.model.SeedModels.MetricSnapshotRow;
import com.trendee.workbench.model.SeedModels.RecoveryFixtureRow;
import com.trendee.workbench.model.SeedModels.SeedData;
import com.trendee.workbench.model.SeedModels.TaskAttemptRow;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * 种子数据前置校验：主键唯一、外键引用、task_key 组成、状态字段、日期格式与版本唯一性。
 * 任何一条不合法都会拒绝整个导入，避免半份脏数据入库。
 */
@Component
public class SeedValidator {

    private static final int MAX_ERRORS = 30;

    public void validate(SeedData data) {
        List<String> errors = new ArrayList<>();
        if (data == null) {
            throw new BadRequestException("种子文件为空");
        }
        List<ConnectorRow> connectors = listOrEmpty(data.connectors(), "connectors", errors);
        List<AssetRow> assets = listOrEmpty(data.assets(), "assets", errors);
        List<IntentRow> intents = listOrEmpty(data.intents(), "intents", errors);
        List<ExpectedTaskRow> expectedTasks = listOrEmpty(data.expectedTasks(), "expected_tasks", errors);
        List<TaskAttemptRow> attempts = listOrEmpty(data.taskAttempts(), "task_attempts", errors);
        List<CollectionRecordRow> captures = listOrEmpty(data.collectionRecords(), "collection_records", errors);
        List<AnalysisResultRow> analyses = listOrEmpty(data.analysisResults(), "analysis_results", errors);
        List<MetricSnapshotRow> snapshots = listOrEmpty(data.metricSnapshots(), "metric_snapshots", errors);
        List<RecoveryFixtureRow> recoveries = listOrEmpty(data.recoveryFixtures(), "recovery_fixtures", errors);

        // 1. 采集源：校验 connector_id/platform 唯一性并收集平台白名单
        Set<String> platforms = new HashSet<>();
        Set<String> connectorIds = new HashSet<>();
        for (ConnectorRow row : connectors) {
            if (row == null) {
                add(errors, "connectors 包含空行");
                continue;
            }
            requireText(errors, "connector.connector_id", row.connectorId());
            requireText(errors, "connector.platform", row.platform());
            unique(errors, "connector_id", connectorIds, row.connectorId());
            if (row.platform() != null) {
                platforms.add(row.platform());
            }
        }

        // 2. 资产：品牌与产品共用 assets 表，brand_id 必须能在资产集合中找到
        Set<String> assetIds = new HashSet<>();
        Set<String> brandIds = new HashSet<>();
        for (AssetRow row : assets) {
            if (row == null) {
                add(errors, "assets 包含空行");
                continue;
            }
            requireText(errors, "asset.asset_id", row.assetId());
            requireText(errors, "asset.asset_type", row.assetType());
            requireText(errors, "asset.asset_name", row.assetName());
            requireText(errors, "asset.brand_id", row.brandId());
            requireText(errors, "asset.tenant_id", row.tenantId());
            unique(errors, "asset_id", assetIds, row.assetId());
            if ("brand".equalsIgnoreCase(row.assetType()) && row.assetId() != null) {
                brandIds.add(row.assetId());
            }
            if (row.brandId() != null) {
                brandIds.add(row.brandId());
            }
        }

        // 3. 用户意图：intent_id 唯一，asset_id 必须引用已有资产
        Set<String> intentIds = new HashSet<>();
        for (IntentRow row : intents) {
            if (row == null) {
                add(errors, "intents 包含空行");
                continue;
            }
            requireText(errors, "intent.intent_id", row.intentId());
            requireText(errors, "intent.asset_id", row.assetId());
            requireText(errors, "intent.question", row.question());
            unique(errors, "intent_id", intentIds, row.intentId());
            requireReference(errors, "intent.asset_id", row.assetId(), assetIds);
        }

        // 4. 应有任务：task_key 必须严格等于 asset_id|platform|business_date，且业务组合唯一
        Set<String> taskKeys = new HashSet<>();
        Set<String> taskBusinessKeys = new HashSet<>();
        Map<String, ExpectedTaskRow> taskIndex = new HashMap<>();
        for (ExpectedTaskRow row : expectedTasks) {
            if (row == null) {
                add(errors, "expected_tasks 包含空行");
                continue;
            }
            requireText(errors, "expected_task.task_key", row.taskKey());
            requireText(errors, "expected_task.asset_id", row.assetId());
            requireText(errors, "expected_task.brand_id", row.brandId());
            requireText(errors, "expected_task.tenant_id", row.tenantId());
            requireText(errors, "expected_task.intent_id", row.intentId());
            requireText(errors, "expected_task.platform", row.platform());
            requireText(errors, "expected_task.business_date", row.businessDate());
            requireText(errors, "expected_task.question", row.question());
            requireText(errors, "expected_task.analysis_due_at", row.analysisDueAt());
            unique(errors, "task_key", taskKeys, row.taskKey());
            if (row.taskKey() != null) {
                taskIndex.putIfAbsent(row.taskKey(), row);
            }
            if (row.assetId() != null && row.platform() != null && row.businessDate() != null) {
                String expectedKey = row.assetId() + "|" + row.platform() + "|" + row.businessDate();
                if (!expectedKey.equals(row.taskKey())) {
                    add(errors, "task_key 不匹配：当前值 " + row.taskKey() + "，期望值 " + expectedKey);
                }
                unique(errors, "(asset_id, platform, business_date)", taskBusinessKeys, expectedKey);
            }
            requireReference(errors, "expected_task.asset_id", row.assetId(), assetIds);
            requireReference(errors, "expected_task.brand_id", row.brandId(), brandIds);
            requireReference(errors, "expected_task.intent_id", row.intentId(), intentIds);
            if (row.platform() != null && !platforms.isEmpty()) {
                requireReference(errors, "expected_task.platform", row.platform(), platforms);
            }
            parseDate(errors, "expected_task.business_date", row.businessDate());
            parseDateTime(errors, "expected_task.analysis_due_at", row.analysisDueAt());
        }

        // 5. 执行尝试：attempt_no 在同一 task 内唯一，finished_at/error_code 允许为空
        Set<String> attemptIds = new HashSet<>();
        Set<String> attemptBusinessKeys = new HashSet<>();
        for (TaskAttemptRow row : attempts) {
            if (row == null) {
                add(errors, "task_attempts 包含空行");
                continue;
            }
            requireText(errors, "attempt.attempt_id", row.attemptId());
            requireText(errors, "attempt.task_key", row.taskKey());
            requireText(errors, "attempt.state", row.state());
            unique(errors, "attempt_id", attemptIds, row.attemptId());
            requireReference(errors, "attempt.task_key", row.taskKey(), taskKeys);
            if (row.attemptNo() == null || row.attemptNo() <= 0) {
                add(errors, "attempt.attempt_no 必须为正数：" + row.attemptId());
            } else if (row.taskKey() != null) {
                unique(errors, "(task_key, attempt_no)", attemptBusinessKeys, row.taskKey() + "#" + row.attemptNo());
            }
            if (row.retryCount() != null && row.retryCount() < 0) {
                add(errors, "attempt.retry_count 不能为负数：" + row.attemptId());
            }
            parseDateTime(errors, "attempt.queued_at", row.queuedAt());
            parseDateTime(errors, "attempt.finished_at", row.finishedAt());
        }

        // 6. 采集记录：capture_id 唯一；raw_answer 必须非空，否则任何证据都不可追溯
        Set<String> captureIds = new HashSet<>();
        Map<String, CollectionRecordRow> captureIndex = new HashMap<>();
        for (CollectionRecordRow row : captures) {
            if (row == null) {
                add(errors, "collection_records 包含空行");
                continue;
            }
            requireText(errors, "capture.capture_id", row.captureId());
            requireText(errors, "capture.task_key", row.taskKey());
            requireText(errors, "capture.raw_answer", row.rawAnswer());
            requireText(errors, "capture.source_url", row.sourceUrl());
            unique(errors, "capture_id", captureIds, row.captureId());
            if (row.captureId() != null) {
                captureIndex.putIfAbsent(row.captureId(), row);
            }
            requireReference(errors, "capture.task_key", row.taskKey(), taskKeys);
            parseDateTime(errors, "capture.captured_at", row.capturedAt());
        }

        // 7. 分析结果：result_version 在同一 task 内唯一；result 的 task_key 必须与 capture 一致
        Set<String> resultIds = new HashSet<>();
        Set<String> resultBusinessKeys = new HashSet<>();
        for (AnalysisResultRow row : analyses) {
            if (row == null) {
                add(errors, "analysis_results 包含空行");
                continue;
            }
            requireText(errors, "result.result_id", row.resultId());
            requireText(errors, "result.task_key", row.taskKey());
            requireText(errors, "result.capture_id", row.captureId());
            requireText(errors, "result.model_mode", row.modelMode());
            requireText(errors, "result.analyzed_at", row.analyzedAt());
            unique(errors, "result_id", resultIds, row.resultId());
            requireReference(errors, "result.task_key", row.taskKey(), taskKeys);
            requireReference(errors, "result.capture_id", row.captureId(), captureIds);
            if (row.captureId() != null && row.taskKey() != null) {
                CollectionRecordRow capture = captureIndex.get(row.captureId());
                if (capture != null && capture.taskKey() != null && !capture.taskKey().equals(row.taskKey())) {
                    add(errors, "分析结果的 task_key 与 capture 不一致：" + row.resultId());
                }
            }
            if (row.resultVersion() == null || row.resultVersion() <= 0) {
                add(errors, "result.result_version 必须为正数：" + row.resultId());
            } else if (row.taskKey() != null) {
                unique(errors, "(task_key, result_version)", resultBusinessKeys, row.taskKey() + "#" + row.resultVersion());
            }
            if (row.citationUrls() == null) {
                add(errors, "result.citation_urls 不能为空：" + row.resultId());
            }
            if (row.riskFlags() == null) {
                add(errors, "result.risk_flags 不能为空：" + row.resultId());
            }
            parseDateTime(errors, "result.analyzed_at", row.analyzedAt());
        }

        // 8. 聚合快照：维度主键唯一，平台与品牌必须来自已有数据
        Set<String> snapshotKeys = new HashSet<>();
        for (MetricSnapshotRow row : snapshots) {
            if (row == null) {
                add(errors, "metric_snapshots 包含空行");
                continue;
            }
            requireText(errors, "snapshot.brand_id", row.brandId());
            requireText(errors, "snapshot.platform", row.platform());
            requireText(errors, "snapshot.business_date", row.businessDate());
            unique(errors, "(brand_id, platform, business_date)", snapshotKeys,
                    row.brandId() + "|" + row.platform() + "|" + row.businessDate());
            requireReference(errors, "snapshot.brand_id", row.brandId(), brandIds);
            if (row.platform() != null && !platforms.isEmpty()) {
                requireReference(errors, "snapshot.platform", row.platform(), platforms);
            }
            parseDate(errors, "snapshot.business_date", row.businessDate());
            parseDateTime(errors, "snapshot.generated_at", row.generatedAt());
        }

        // 9. 补采 fixture：每个 task 最多一条，且必须属于某个应有任务
        Set<String> recoveryKeys = new HashSet<>();
        for (RecoveryFixtureRow row : recoveries) {
            if (row == null) {
                add(errors, "recovery_fixtures 包含空行");
                continue;
            }
            requireText(errors, "recovery.task_key", row.taskKey());
            requireText(errors, "recovery.raw_answer", row.rawAnswer());
            requireText(errors, "recovery.source_url", row.sourceUrl());
            unique(errors, "recovery.task_key", recoveryKeys, row.taskKey());
            requireReference(errors, "recovery.task_key", row.taskKey(), taskKeys);
        }

        // 10. 汇总全部校验错误；错误数量较多时只返回前 MAX_ERRORS 条
        if (!errors.isEmpty()) {
            int shown = Math.min(errors.size(), MAX_ERRORS);
            throw new BadRequestException("种子数据校验失败（共 " + errors.size() + " 个错误）："
                    + String.join("; ", errors.subList(0, shown)));
        }
    }

    private static <T> List<T> listOrEmpty(List<T> list, String name, List<String> errors) {
        if (list == null) {
            add(errors, name + " 缺失");
            return List.of();
        }
        return list;
    }

    private static void requireText(List<String> errors, String field, String value) {
        if (value == null || value.isBlank()) {
            add(errors, field + " 不能为空");
        }
    }

    private static void unique(List<String> errors, String field, Set<String> seen, String value) {
        if (value == null) {
            return;
        }
        if (!seen.add(value)) {
            add(errors, field + " 重复：" + value);
        }
    }

    private static void requireReference(List<String> errors, String field, String value, Set<String> known) {
        if (value != null && !known.contains(value)) {
            add(errors, field + " 引用了不存在的 ID：" + value);
        }
    }

    private static void parseDate(List<String> errors, String field, String value) {
        if (value == null || value.isBlank()) {
            return;
        }
        try {
            LocalDate.parse(value);
        } catch (RuntimeException ex) {
            add(errors, field + " 不是合法的 ISO 日期：" + value);
        }
    }

    private static void parseDateTime(List<String> errors, String field, String value) {
        if (value == null || value.isBlank()) {
            return;
        }
        try {
            LocalDateTime.parse(value);
        } catch (RuntimeException ex) {
            add(errors, field + " 不是合法的 ISO 本地日期时间：" + value);
        }
    }

    private static void add(List<String> errors, String message) {
        if (errors.size() < MAX_ERRORS) {
            errors.add(message);
        }
    }
}
