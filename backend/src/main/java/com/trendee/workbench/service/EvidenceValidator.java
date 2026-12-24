package com.trendee.workbench.service;

import com.trendee.workbench.model.AnalysisDraft;
import com.trendee.workbench.model.SeedModels.AnalysisResultRow;
import com.trendee.workbench.model.SeedModels.CollectionRecordRow;
import com.trendee.workbench.model.ValidationResult;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * 证据与引用校验器，是“结果可信性”的唯一实现：
 * - evidence_text 必须逐字出现在该条 capture 的 raw_answer 中；
 * - citation_urls 为空数组（未提及/无引用场景允许）或每个 URL 都等于 capture.source_url；
 * - capture 必须 payload_valid=true。
 * 分析入库和巡检审计都调用这里，保证口径一致。
 */
@Component
public class EvidenceValidator {

    /** 校验已落库的分析结果（种子或实时结果）相对其关联 capture 是否有效。 */
    public ValidationResult validate(AnalysisResultRow result, CollectionRecordRow capture) {
        // 1. 校验采集记录有效性：存在、payload_valid=true 且原始回答非空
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
        // 2. 没有分析结果直接判无效并保留原因
        if (result == null) {
            issues.add("NO_ANALYSIS");
            return ValidationResult.of(captureValid, false, false, issues);
        }
        // 3. 校验证据原文可追溯（evidence_text 必须是 raw_answer 的子串）
        boolean evidenceValid = evidenceValid(result.evidenceText(), capture == null ? null : capture.rawAnswer(), issues);
        // 4. 校验引用来源（空数组合法；非空时每个 URL 必须等于 source_url）
        boolean citationValid = citationValid(result.citationUrls(), capture == null ? null : capture.sourceUrl(), issues);
        return ValidationResult.of(captureValid, evidenceValid, citationValid, issues);
    }

    /**
     * 校验模型草稿（写入数据库前）：除证据/引用外，还要求 summary 与 sentiment 非空，
     * 模型输出结构缺字段时直接判为非法，避免产生看似有效的结果。
     */
    public ValidationResult validateDraft(AnalysisDraft draft, String rawAnswer, String sourceUrl) {
        // 1. 校验原始回答非空
        boolean captureValid = rawAnswer != null && !rawAnswer.isBlank();
        List<String> issues = new ArrayList<>();
        if (!captureValid) {
            issues.add("RAW_ANSWER_EMPTY");
        }
        // 2. 模型草稿为空直接判无效
        if (draft == null) {
            issues.add("NO_ANALYSIS");
            return ValidationResult.of(captureValid, false, false, issues);
        }
        // 3. 校验 summary / sentiment 等必填结构字段
        if (draft.summary() == null || draft.summary().isBlank()) {
            issues.add("SUMMARY_EMPTY");
        }
        if (draft.sentiment() == null || draft.sentiment().isBlank()) {
            issues.add("SENTIMENT_EMPTY");
        }
        // 4. 复用证据与引用校验规则，失败时返回具体 issues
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
