package com.trendee.workbench.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 巡检发现的单条异常候选；尚未落库时使用该模型，详情 Map 允许包含 null 值（例如空的 errorCode）。
 */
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
