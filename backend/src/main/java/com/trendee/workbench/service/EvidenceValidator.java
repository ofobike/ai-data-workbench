package com.trendee.workbench.service;

import com.trendee.workbench.model.AnalysisDraft;
import com.trendee.workbench.model.SeedModels.AnalysisResultRow;
import com.trendee.workbench.model.SeedModels.CollectionRecordRow;
import com.trendee.workbench.model.ValidationResult;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

// 证据校验入口：入库和巡检共用。
// evidenceText 必须是 rawAnswer 的子串；citationUrls 可以为空，非空时每个都要等于 sourceUrl。
@Component
public class EvidenceValidator {

    // 校验已落库的结果（种子数据或实时解析的结果）。
    public ValidationResult validate(AnalysisResultRow result, CollectionRecordRow capture) {
        // 1. capture 要存在、payload_valid=true 且 raw_answer 非空
        boolean captureValid = capture != null && Boolean.TRUE.equals(capture.payloadValid())
                && capture.rawAnswer() != null && !capture.rawAnswer().isBlank();
        List<String> issues = new ArrayList<>();
        if (capture == null) {
            issues.add("NO_CAPTURE");
        } else if (!Boolean.TRUE.equals(capture.payloadValid())) {
            issues.add("CAPTURE_PAYLOAD_INVALID");
        } else if (capture.rawAnswer() == null || capture.rawAnswer().isBlank()) {
            issues.add("RAW_ANSWER_EMPTY");
        }
        // 2. 没有分析结果，附上 NO_ANALYSIS
        if (result == null) {
            issues.add("NO_ANALYSIS");
            return ValidationResult.of(captureValid, false, false, issues);
        }
        // 3. evidence_text 必须在 raw_answer 里能原样搜到
        boolean evidenceValid = evidenceValid(result.evidenceText(), capture == null ? null : capture.rawAnswer(), issues);
        // 4. citation_urls 为空合法；有值就必须等于 capture.source_url
        boolean citationValid = citationValid(result.citationUrls(), capture == null ? null : capture.sourceUrl(), issues);
        return ValidationResult.of(captureValid, evidenceValid, citationValid, issues);
    }

    // 模型输出入库前的校验；除了证据/引用，还要求 summary/sentiment 非空。
    public ValidationResult validateDraft(AnalysisDraft draft, String rawAnswer, String sourceUrl) {
        // 1. rawAnswer 不能为空
        boolean captureValid = rawAnswer != null && !rawAnswer.isBlank();
        List<String> issues = new ArrayList<>();
        if (!captureValid) {
            issues.add("RAW_ANSWER_EMPTY");
        }
        // 2. 草稿为空直接判无效
        if (draft == null) {
            issues.add("NO_ANALYSIS");
            return ValidationResult.of(captureValid, false, false, issues);
        }
        // 3. summary/sentiment 必填
        if (draft.summary() == null || draft.summary().isBlank()) {
            issues.add("SUMMARY_EMPTY");
        }
        if (draft.sentiment() == null || draft.sentiment().isBlank()) {
            issues.add("SENTIMENT_EMPTY");
        }
        // 4. 复用证据和引用校验，具体问题写进 issues
        boolean evidenceValid = evidenceValid(draft.evidenceText(), rawAnswer, issues);
        boolean citationValid = citationValid(draft.citationUrls(), sourceUrl, issues);
        return ValidationResult.of(captureValid, evidenceValid, citationValid, issues);
    }

    private boolean evidenceValid(String evidenceText, String rawAnswer, List<String> issues) {
        if (evidenceText == null || evidenceText.isBlank()) {
            issues.add("EVIDENCE_EMPTY");
            return false;
        }
        if (rawAnswer == null || !rawAnswer.contains(evidenceText)) {
            issues.add("EVIDENCE_NOT_IN_RAW_ANSWER");
            return false;
        }
        return true;
    }

    private boolean citationValid(List<String> citationUrls, String sourceUrl, List<String> issues) {
        if (citationUrls == null) {
            issues.add("CITATION_LIST_NULL");
            return false;
        }
        if (citationUrls.isEmpty()) {
            return true;
        }
        if (sourceUrl == null || sourceUrl.isBlank()) {
            issues.add("SOURCE_URL_EMPTY");
            return false;
        }
        for (String url : citationUrls) {
            if (url == null || !url.equals(sourceUrl)) {
                issues.add("CITATION_NOT_SOURCE_URL");
                return false;
            }
        }
        return true;
    }
}
