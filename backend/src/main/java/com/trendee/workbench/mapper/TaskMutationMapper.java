package com.trendee.workbench.mapper;

import com.trendee.workbench.model.SeedModels.AnalysisResultRow;
import com.trendee.workbench.model.SeedModels.CollectionRecordRow;
import com.trendee.workbench.model.SeedModels.TaskAttemptRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

// SQL 在 resources/mapper/TaskMutationMapper.xml；序号递增和唯一约束由表结构兜底。
@Mapper
public interface TaskMutationMapper {

    int nextAttemptNo(@Param("taskKey") String taskKey);

    int nextRetryCount(@Param("taskKey") String taskKey);

    // 查询下一个版本号后必须紧接着插入，调用方需要加锁处理并发。
    int nextResultVersion(@Param("taskKey") String taskKey);

    void insertAttempt(@Param("attempt") TaskAttemptRow row);

    void updateAttemptState(@Param("attemptId") String attemptId, @Param("state") String state,
            @Param("finishedAt") String finishedAt, @Param("errorCode") String errorCode);

    void insertCapture(@Param("capture") CollectionRecordRow row);

    void insertAnalysisResult(@Param("result") AnalysisResultRow row);
}
