package com.trendee.workbench.model;

/** 传入分析器的只读上下文：目标资产、原始回答与来源 URL，禁止把其他任务数据混入。 */
public record AnalysisInput(
        String taskKey,
        String assetName,
        String brandName,
        String question,
        String rawAnswer,
        String sourceUrl) {
}
