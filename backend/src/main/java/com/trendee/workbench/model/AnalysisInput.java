package com.trendee.workbench.model;

// 单条回答的分析输入，只包含当前任务的上下文。
public record AnalysisInput(
        String taskKey,
        String assetName,
        String brandName,
        String question,
        String rawAnswer,
        String sourceUrl) {
}
