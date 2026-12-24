package com.trendee.workbench.model;

// 记录恢复前后的任务快照，用于展示和审计。
public record RecoveryActionRow(
        String actionId,
        String jobId,
        String anomalyId,
        String taskKey,
        String actionType,
        String status,
        String beforeStateJson,
        String afterStateJson,
        String message,
        String createdAt,
        String finishedAt) {
}
