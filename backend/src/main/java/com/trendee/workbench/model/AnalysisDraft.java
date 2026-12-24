package com.trendee.workbench.model;

import java.util.List;

// 分析器输出的草稿，落库前还要过一遍 EvidenceValidator。
public record AnalysisDraft(
        String summary,
        boolean brandMentioned,
        boolean recommended,
        String sentiment,
        String evidenceText,
        List<String> citationUrls,
        List<String> riskFlags) {
}
