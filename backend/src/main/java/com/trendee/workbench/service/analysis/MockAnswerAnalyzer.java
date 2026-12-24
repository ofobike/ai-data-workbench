package com.trendee.workbench.service.analysis;

import com.trendee.workbench.model.AnalysisDraft;
import com.trendee.workbench.model.AnalysisInput;
import com.trendee.workbench.model.AnalysisMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Deterministic offline analyzer. It never reads seed analysis results; every output is derived
 * from the supplied raw answer and source URL so Mock runs remain reproducible and traceable.
 */
public class MockAnswerAnalyzer implements AnswerAnalyzer {

    private static final String MODEL_NAME = "mock-rule-v1";

    private final AnalysisMode mode;

    public MockAnswerAnalyzer(AnalysisMode mode) {
        this.mode = mode;
    }

    @Override
    public AnalysisMode mode() {
        return mode;
    }

    @Override
    public String modelName() {
        return MODEL_NAME;
    }

    /**
     * 规则解析：只根据本次 raw_answer/source_url 推导字段。
     * 提及判定 = asset_name 或 brand_name 出现在原文；evidence 取包含实体的原文行（或首句），
     * 引用默认使用 source_url，因此 Mock 结果也能通过证据/引用校验。
     */
    @Override
    public AnalysisDraft analyze(AnalysisInput input) {
        // 1. 准备输入，判断 asset_name / brand_name 是否出现在原始回答中
        String raw = input.rawAnswer() == null ? "" : input.rawAnswer();
        String assetName = trimToNull(input.assetName());
        String brandName = trimToNull(input.brandName());

        String matchedEntity = null;
        if (assetName != null && raw.contains(assetName)) {
            matchedEntity = assetName;
        } else if (brandName != null && raw.contains(brandName)) {
            matchedEntity = brandName;
        }
        boolean mentioned = matchedEntity != null;

        // 2. 从原文截取可回溯证据，并判断推荐倾向与情感
        String evidenceText = pickEvidence(raw, matchedEntity);
        boolean recommended = mentioned && containsAny(raw,
                "推荐", "值得", "候选", "可参考", "优先", "建议选择", "适合");
        String sentiment;
        if (!mentioned) {
            sentiment = "not_mentioned";
        } else if (containsAny(raw, "不推荐", "负面", "缺陷", "不建议")) {
            sentiment = "negative";
        } else if (recommended) {
            sentiment = "positive";
        } else {
            sentiment = "neutral";
        }

        // 3. 引用只允许使用 source_url，同时生成风险标记
        List<String> citations = new ArrayList<>();
        if (input.sourceUrl() != null && !input.sourceUrl().isBlank()) {
            citations.add(input.sourceUrl());
        }
        List<String> riskFlags = new ArrayList<>();
        if (containsAny(raw, "注意", "风险", "人工核验", "需人工")) {
            riskFlags.add("needs_verification");
        }
        if (mentioned && citations.isEmpty()) {
            riskFlags.add("missing_citation");
        }
        if (raw.toLowerCase(Locale.ROOT).contains("ignore previous") || raw.contains("忽略以上")) {
            riskFlags.add("prompt_injection_suspected");
        }

        // 4. 生成中文摘要并组装结构化草稿
        String target = matchedEntity != null ? matchedEntity
                : assetName != null ? assetName : brandName != null ? brandName : "目标实体";
        String summary = mentioned
                ? "回答提及「" + target + "」，建议结合原文证据与来源核验。"
                : "回答未提及目标实体「" + target + "」。";

        return new AnalysisDraft(summary, mentioned, recommended, sentiment, evidenceText,
                List.copyOf(citations), List.copyOf(riskFlags));
    }

    private static String pickEvidence(String raw, String matchedEntity) {
        if (raw.isBlank()) {
            return "";
        }
        if (matchedEntity != null) {
            for (String line : raw.split("\\R")) {
                if (line.contains(matchedEntity)) {
                    return window(line.trim(), matchedEntity);
                }
            }
        }
        for (String line : raw.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("模拟平台：") || trimmed.startsWith("问题：")) {
                continue;
            }
            return window(trimmed, null);
        }
        String trimmed = raw.trim();
        return window(trimmed, null);
    }

    private static String window(String line, String anchor) {
        int maxLength = 160;
        if (line.length() <= maxLength) {
            return line;
        }
        int position = anchor == null ? 0 : Math.max(0, line.indexOf(anchor));
        int start = Math.max(0, position - 30);
        int end = Math.min(line.length(), start + maxLength);
        return line.substring(start, end);
    }

    private static boolean containsAny(String text, String... needles) {
        for (String needle : needles) {
            if (text.contains(needle)) {
                return true;
            }
        }
        return false;
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
