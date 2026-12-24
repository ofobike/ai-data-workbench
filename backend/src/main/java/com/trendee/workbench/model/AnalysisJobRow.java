package com.trendee.workbench.model;

public record AnalysisJobRow(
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
