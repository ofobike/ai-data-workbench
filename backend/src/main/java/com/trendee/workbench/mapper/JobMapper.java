package com.trendee.workbench.mapper;

import com.trendee.workbench.model.AnalysisJobRow;
import com.trendee.workbench.model.RecoveryActionRow;
import java.util.List;
import java.util.Optional;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 异步 job 与恢复动作 Mapper，SQL 定义在 resources/mapper/JobMapper.xml。
 * 幂等的最终防线仍是数据库唯一键：request_id、active_reparse_capture、active_recovery_task。
 */
@Mapper
public interface JobMapper {

    /** 创建异步 job（初始 QUEUED）。 */
    void insertJob(@Param("job") AnalysisJobRow row);

    /** 按 jobId 查询异步任务状态。 */
    Optional<AnalysisJobRow> findJob(@Param("jobId") String jobId);

    /** 查询 capture 的活跃 reparse job（依赖生成列唯一索引）。 */
    Optional<AnalysisJobRow> findActiveReparseJob(@Param("captureId") String captureId);

    /** 查询 task 的活跃 recovery job（依赖生成列唯一索引）。 */
    Optional<AnalysisJobRow> findActiveRecoveryJob(@Param("taskKey") String taskKey);

    /** 幂等键查询：同一 Idempotency-Key 返回原 job。 */
    Optional<AnalysisJobRow> findByRequestId(@Param("requestId") String requestId);

    /** 任务相关的全部异步 job，按创建时间倒序。 */
    List<AnalysisJobRow> findJobsByTask(@Param("taskKey") String taskKey);

    /** CAS 迁移 QUEUED → RUNNING，返回 0 表示已被其他线程处理。 */
    int markJobRunning(@Param("jobId") String jobId, @Param("startedAt") String startedAt);

    /** 标记 job 成功并记录 resultId。 */
    void markJobSucceeded(@Param("jobId") String jobId, @Param("resultId") String resultId,
            @Param("finishedAt") String finishedAt);

    /** 标记 job 失败并保留错误原因。 */
    void markJobFailed(@Param("jobId") String jobId, @Param("errorMessage") String errorMessage,
            @Param("finishedAt") String finishedAt);

    /** 创建恢复动作留痕（包含 beforeStateJson）。 */
    void insertRecoveryAction(@Param("action") RecoveryActionRow row);

    /** 按 actionId 查询恢复动作。 */
    Optional<RecoveryActionRow> findRecoveryAction(@Param("actionId") String actionId);

    /** 通过 jobId 反查恢复动作。 */
    Optional<RecoveryActionRow> findRecoveryActionByJob(@Param("jobId") String jobId);

    /** 任务的恢复动作历史，按创建时间倒序。 */
    List<RecoveryActionRow> findRecoveryActionsByTask(@Param("taskKey") String taskKey);

    /** 恢复动作进入 RUNNING。 */
    void markRecoveryActionRunning(@Param("actionId") String actionId, @Param("message") String message);

    /** 结束恢复动作并写入 afterStateJson。 */
    void finishRecoveryAction(@Param("actionId") String actionId, @Param("status") String status,
            @Param("afterStateJson") String afterStateJson, @Param("message") String message,
            @Param("finishedAt") String finishedAt);
}
