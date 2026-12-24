package com.trendee.workbench.model;

import java.util.List;

/**
 * 分析结果校验结果：captureValid 校验采集记录有效性；evidenceValid 校验证据是原文子串；
 * citationValid 校验引用为空或等于 source_url；validResult 为三者同时满足。
 */
public record ValidationResult(
        boolean captureValid,
        boolean evidenceValid,
        boolean citationValid,
        boolean validResult,
        List<String> issues) {

    public static ValidationResult of(boolean captureValid, boolean evidenceValid, boolean citationValid, List<String> issues) {
        return new ValidationResult(captureValid, evidenceValid, citationValid,
                captureValid && evidenceValid && citationValid, List.copyOf(issues));
    }
}
