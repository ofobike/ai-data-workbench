package com.trendee.workbench.model;

import java.util.List;

// captureValid/evidenceValid/citationValid 都通过时 validResult 才为 true。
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
