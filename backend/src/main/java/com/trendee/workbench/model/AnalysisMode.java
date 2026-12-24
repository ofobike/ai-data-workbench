package com.trendee.workbench.model;

/** 分析模式：MOCK 为本地规则解析，LIVE 通过 LangChain4j 调用真实模型。 */
public enum AnalysisMode {
    MOCK,
    LIVE;

    public static AnalysisMode from(String value) {
        if (value == null) {
            return MOCK;
        }
        return switch (value.trim().toLowerCase()) {
            case "live" -> LIVE;
            case "mock" -> MOCK;
            default -> throw new IllegalArgumentException("不支持的分析模式：" + value);
        };
    }
}
