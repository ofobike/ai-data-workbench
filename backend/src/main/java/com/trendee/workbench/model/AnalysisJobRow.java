package com.trendee.workbench.model;

/** analysis_jobs 表行模型：异步解析/恢复任务的状态、幂等键与错误信息。 */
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
