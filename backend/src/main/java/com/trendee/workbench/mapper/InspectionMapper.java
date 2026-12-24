package com.trendee.workbench.mapper;

import com.trendee.workbench.model.InspectionAnomalyRow;
import com.trendee.workbench.model.InspectionRunRow;
import java.util.List;
import java.util.Optional;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

// SQL 在 resources/mapper/InspectionMapper.xml；巡检批次历史保留作为审计记录。
@Mapper
public interface InspectionMapper {

    void insertRun(@Param("run") InspectionRunRow row);

    void finishRun(@Param("runId") String runId, @Param("finishedAt") String finishedAt,
            @Param("expectedCount") int expectedCount, @Param("validCompletedCount") int validCompletedCount,
            @Param("anomalyCount") int anomalyCount, @Param("summaryJson") String summaryJson);

    void insertAnomaly(@Param("anomaly") InspectionAnomalyRow row);

    Optional<InspectionRunRow> findLatestRun();

    Optional<InspectionRunRow> findRun(@Param("runId") String runId);

    List<InspectionAnomalyRow> findAnomaliesByRun(@Param("runId") String runId);

    // duplicate_attempt 不自动标 RESOLVED，历史重复执行需要保留审计。
    int resolveOpenAnomaliesForLatestRun(@Param("taskKey") String taskKey, @Param("resolvedBy") String resolvedBy,
            @Param("resolvedAt") String resolvedAt);

    Optional<InspectionAnomalyRow> findAnomaly(@Param("anomalyId") String anomalyId);

    Optional<InspectionAnomalyRow> findOpenAnomalyForLatestRun(@Param("taskKey") String taskKey);
}
