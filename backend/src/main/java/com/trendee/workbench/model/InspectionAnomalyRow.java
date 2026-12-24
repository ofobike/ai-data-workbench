package com.trendee.workbench.model;

/** 巡检异常明细行模型；task_key 可为空（聚合快照级异常）。 */
public record InspectionAnomalyRow(
        String anomalyId,
        String runId,
        String taskKey,
        String captureId,
        String resultId,
        String anomalyType,
        String severity,
        String status,
        String detailsJson,
        String detectedAt,
        String resolvedAt,
        String resolvedBy) {
}
