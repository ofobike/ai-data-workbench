package com.trendee.workbench.mapper;

import com.trendee.workbench.model.InspectionAnomalyRow;
import com.trendee.workbench.model.InspectionRunRow;
import java.util.List;
import java.util.Optional;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 巡检批次与异常明细 Mapper，SQL 定义在 resources/mapper/InspectionMapper.xml。
 * 每次巡检新增一条 run 和若干 anomalies；历史批次保留作为审计记录。
 */
@Mapper
public interface InspectionMapper {

    /** 创建巡检批次（RUNNING）。 */
    void insertRun(@Param("run") InspectionRunRow row);

    /** 完成巡检批次并回写计数与汇总 JSON。 */
    void finishRun(@Param("runId") String runId, @Param("finishedAt") String finishedAt,
            @Param("expectedCount") int expectedCount, @Param("validCompletedCount") int validCompletedCount,
            @Param("anomalyCount") int anomalyCount, @Param("summaryJson") String summaryJson);

    /** 写入一条巡检异常发现。 */
    void insertAnomaly(@Param("anomaly") InspectionAnomalyRow row);

    /** 最近一次巡检批次。 */
    Optional<InspectionRunRow> findLatestRun();

    /** 按 runId 查询巡检批次。 */
    Optional<InspectionRunRow> findRun(@Param("runId") String runId);

    /** 查询一个批次的全部异常明细。 */
    List<InspectionAnomalyRow> findAnomaliesByRun(@Param("runId") String runId);

    /** 恢复成功后，将最近巡检中该任务的 OPEN 异常标记 RESOLVED（duplicate_attempt 除外）。 */
    int resolveOpenAnomaliesForLatestRun(@Param("taskKey") String taskKey, @Param("resolvedBy") String resolvedBy,
            @Param("resolvedAt") String resolvedAt);

    /** 按 anomalyId 查询异常详情。 */
    Optional<InspectionAnomalyRow> findAnomaly(@Param("anomalyId") String anomalyId);

    /** 查找最近巡检中该任务优先级最高的 OPEN 异常。 */
    Optional<InspectionAnomalyRow> findOpenAnomalyForLatestRun(@Param("taskKey") String taskKey);
}
