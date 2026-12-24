package com.trendee.workbench.mapper;

import com.trendee.workbench.model.SeedModels.AnalysisResultRow;
import com.trendee.workbench.model.SeedModels.CollectionRecordRow;
import com.trendee.workbench.model.SeedModels.TaskAttemptRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 运行态写 Mapper：新增 attempt/capture/analysis_result 与递增序号查询。
 * SQL 定义在 resources/mapper/TaskMutationMapper.xml，唯一约束由 MySQL 表结构兜底。
 */
@Mapper
public interface TaskMutationMapper {

    /** 下一个 attempt_no（当前最大值 + 1）。 */
    int nextAttemptNo(@Param("taskKey") String taskKey);

    /** 下一次 retry_count（当前最大值 + 1）。 */
    int nextRetryCount(@Param("taskKey") String taskKey);

    /** 下一个 result_version；调用方与插入放在同一临界区。 */
    int nextResultVersion(@Param("taskKey") String taskKey);

    /** 恢复流程新增 attempt。 */
    void insertAttempt(@Param("attempt") TaskAttemptRow row);

    /** 更新 attempt 状态与完成/失败信息。 */
    void updateAttemptState(@Param("attemptId") String attemptId, @Param("state") String state,
            @Param("finishedAt") String finishedAt, @Param("errorCode") String errorCode);

    /** 恢复流程写入新的离线采集回答。 */
    void insertCapture(@Param("capture") CollectionRecordRow row);

    /** 写入新的分析结果版本。 */
    void insertAnalysisResult(@Param("result") AnalysisResultRow row);
}
