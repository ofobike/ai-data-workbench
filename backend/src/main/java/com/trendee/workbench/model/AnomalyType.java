package com.trendee.workbench.model;

/**
 * 巡检异常类型及默认严重级别。
 * code 是写入 inspection_anomalies.anomaly_type 的稳定字符串，前端按 code 展示。
 */
public enum AnomalyType {
    MISSING_TASK("missing_task", "HIGH"),
    COLLECTION_FAILED("collection_failed", "HIGH"),
    ANALYSIS_FAILED("analysis_failed", "HIGH"),
    RUNNING_STALE("running_stale", "HIGH"),
    QUEUED_STALE("queued_stale", "HIGH"),
    COMPLETED_WITHOUT_RESULT("completed_without_result", "HIGH"),
    DUPLICATE_ATTEMPT("duplicate_attempt", "MEDIUM"),
    INVALID_EVIDENCE("invalid_evidence", "HIGH"),
    UNSUPPORTED_CITATION("unsupported_citation", "HIGH"),
    AGGREGATE_INCONSISTENCY("aggregate_inconsistency", "MEDIUM");

    private final String code;
    private final String defaultSeverity;

    AnomalyType(String code, String defaultSeverity) {
        this.code = code;
        this.defaultSeverity = defaultSeverity;
    }

    public String code() {
        return code;
    }

    public String defaultSeverity() {
        return defaultSeverity;
    }

    public static AnomalyType fromCode(String code) {
        if (code == null) {
            return null;
        }
        for (AnomalyType type : values()) {
            if (type.code.equals(code)) {
                return type;
            }
        }
        return null;
    }
}
