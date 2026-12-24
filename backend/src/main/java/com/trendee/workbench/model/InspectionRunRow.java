package com.trendee.workbench.model;

/** 巡检批次行模型：expected/valid/anomaly 计数与汇总 JSON。 */
public record InspectionRunRow(
        String runId,
        String startedAt,
        String finishedAt,
        String asOf,
        String status,
        int expectedCount,
        int validCompletedCount,
        int anomalyCount,
        String summaryJson) {
}
