package com.trendee.workbench.model;

import java.util.List;

/** 分析器产出的结构化 JSON 草稿；写入数据库前必须通过 EvidenceValidator 校验。 */
public record AnalysisDraft(
        String summary,
        boolean brandMentioned,
        boolean recommended,
        String sentiment,
        String evidenceText,
        List<String> citationUrls,
        List<String> riskFlags) {
}
