package com.trendee.workbench.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

// 巡检时的异常候选，details 里允许放 null（比如空的 errorCode）。
public record AnomalyCandidate(
        String taskKey,
        String captureId,
        String resultId,
        AnomalyType type,
        String severity,
        String status,
        Map<String, Object> details) {

    public static AnomalyCandidate open(String taskKey, String captureId, String resultId, AnomalyType type,
            Map<String, Object> details) {
        return new AnomalyCandidate(taskKey, captureId, resultId, type, type.defaultSeverity(),
                AnomalyStatus.OPEN.name(), immutableCopy(details));
    }

    public static AnomalyCandidate superseded(String taskKey, String captureId, String resultId, AnomalyType type,
            Map<String, Object> details) {
        return new AnomalyCandidate(taskKey, captureId, resultId, type, type.defaultSeverity(),
                AnomalyStatus.SUPERSEDED.name(), immutableCopy(details));
    }

    private static Map<String, Object> immutableCopy(Map<String, Object> details) {
        if (details == null || details.isEmpty()) {
            return Map.of();
        }
        return Collections.unmodifiableMap(new LinkedHashMap<>(details));
    }
}
