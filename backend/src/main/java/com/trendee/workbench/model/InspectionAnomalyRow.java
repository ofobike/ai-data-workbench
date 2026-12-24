package com.trendee.workbench.model;

// 聚合快照级异常的 task_key 会是 null。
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
