package com.trendee.workbench.mapper;

import com.trendee.workbench.model.AnalysisJobRow;
import com.trendee.workbench.model.RecoveryActionRow;
import java.util.List;
import java.util.Optional;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

// SQL 在 resources/mapper/JobMapper.xml；幂等最后由 request_id 和两个 active 生成列唯一索引兜底。
@Mapper
public interface JobMapper {

    void insertJob(@Param("job") AnalysisJobRow row);

    Optional<AnalysisJobRow> findJob(@Param("jobId") String jobId);

    Optional<AnalysisJobRow> findActiveReparseJob(@Param("captureId") String captureId);

    Optional<AnalysisJobRow> findActiveRecoveryJob(@Param("taskKey") String taskKey);

    Optional<AnalysisJobRow> findByRequestId(@Param("requestId") String requestId);

    List<AnalysisJobRow> findJobsByTask(@Param("taskKey") String taskKey);

    // CAS：只有 QUEUED 能进 RUNNING，返回 0 说明已被其他线程抢到。
    int markJobRunning(@Param("jobId") String jobId, @Param("startedAt") String startedAt);

    void markJobSucceeded(@Param("jobId") String jobId, @Param("resultId") String resultId,
            @Param("finishedAt") String finishedAt);

    void markJobFailed(@Param("jobId") String jobId, @Param("errorMessage") String errorMessage,
            @Param("finishedAt") String finishedAt);

    void insertRecoveryAction(@Param("action") RecoveryActionRow row);

    Optional<RecoveryActionRow> findRecoveryAction(@Param("actionId") String actionId);

    Optional<RecoveryActionRow> findRecoveryActionByJob(@Param("jobId") String jobId);

    List<RecoveryActionRow> findRecoveryActionsByTask(@Param("taskKey") String taskKey);

    void markRecoveryActionRunning(@Param("actionId") String actionId, @Param("message") String message);

    void finishRecoveryAction(@Param("actionId") String actionId, @Param("status") String status,
            @Param("afterStateJson") String afterStateJson, @Param("message") String message,
            @Param("finishedAt") String finishedAt);
}
