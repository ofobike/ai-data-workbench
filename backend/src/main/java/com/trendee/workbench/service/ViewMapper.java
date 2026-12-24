package com.trendee.workbench.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.trendee.workbench.dto.ApiDtos.InspectionAnomalyView;
import com.trendee.workbench.dto.ApiDtos.InspectionRunView;
import com.trendee.workbench.dto.ApiDtos.JobView;
import com.trendee.workbench.dto.ApiDtos.RecoveryActionView;
import com.trendee.workbench.model.AnalysisJobRow;
import com.trendee.workbench.model.InspectionAnomalyRow;
import com.trendee.workbench.model.InspectionRunRow;
import com.trendee.workbench.model.RecoveryActionRow;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * 运行态行模型 → API DTO 的转换器，同时负责解析数据库中的 JSON 文本字段。
 * 集中处理 JsonNode/Map 解析，Service 层不需要重复写 try/catch。
 */
@Component
public class ViewMapper {

    private static final TypeReference<Map<String, Object>> OBJECT_MAP = new TypeReference<>() {
    };

    private final ObjectMapper objectMapper;

    public ViewMapper(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public JobView jobView(AnalysisJobRow row) {
        return new JobView(
                row.jobId(),
                row.jobType(),
                row.taskKey(),
                row.captureId(),
                row.requestId(),
                row.status(),
                row.mode(),
                row.resultId(),
                row.errorMessage(),
                row.createdAt(),
                row.startedAt(),
                row.finishedAt());
    }

    public RecoveryActionView recoveryActionView(RecoveryActionRow row) {
        return new RecoveryActionView(
                row.actionId(),
                row.jobId(),
                row.anomalyId(),
                row.taskKey(),
                row.actionType(),
                row.status(),
                readTree(row.beforeStateJson()),
                readTree(row.afterStateJson()),
                row.message(),
                row.createdAt(),
                row.finishedAt());
    }

    public InspectionAnomalyView anomalyView(InspectionAnomalyRow row) {
        return new InspectionAnomalyView(
                row.anomalyId(),
                row.runId(),
                row.taskKey(),
                row.captureId(),
                row.resultId(),
                row.anomalyType(),
                row.severity(),
                row.status(),
                readMap(row.detailsJson()),
                row.detectedAt(),
                row.resolvedAt(),
                row.resolvedBy());
    }

    public InspectionRunView runView(InspectionRunRow row, List<InspectionAnomalyRow> anomalies) {
        Map<String, Object> summary = readMap(row.summaryJson());
        long anomalyTaskCount = 0;
        Object value = summary.get("anomalyTaskCount");
        if (value instanceof Number number) {
            anomalyTaskCount = number.longValue();
        }
        List<InspectionAnomalyView> anomalyViews = anomalies.stream().map(this::anomalyView).toList();
        return new InspectionRunView(
                row.runId(),
                row.startedAt(),
                row.finishedAt(),
                row.asOf(),
                row.status(),
                row.expectedCount(),
                row.validCompletedCount(),
                row.anomalyCount(),
                anomalyTaskCount,
                summary,
                anomalyViews);
    }

    public String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("JSON 序列化失败", ex);
        }
    }

    private JsonNode readTree(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readTree(json);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("数据库中的 JSON 内容非法：" + json, ex);
        }
    }

    private Map<String, Object> readMap(String json) {
        if (json == null || json.isBlank()) {
            return new LinkedHashMap<>();
        }
        try {
            return objectMapper.readValue(json, OBJECT_MAP);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("数据库中的 JSON 对象非法：" + json, ex);
        }
    }
}
