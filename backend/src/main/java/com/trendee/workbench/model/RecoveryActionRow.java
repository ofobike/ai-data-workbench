package com.trendee.workbench.model;

/** 恢复动作留痕：beforeStateJson/afterStateJson 保存补采前后任务状态快照。 */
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
