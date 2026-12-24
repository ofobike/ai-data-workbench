package com.trendee.workbench.model;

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
