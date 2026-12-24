package com.trendee.workbench.mapper;

import com.trendee.workbench.model.SeedModels.AnalysisResultRow;
import com.trendee.workbench.model.SeedModels.AssetRow;
import com.trendee.workbench.model.SeedModels.CollectionRecordRow;
import com.trendee.workbench.model.SeedModels.ExpectedTaskRow;
import com.trendee.workbench.model.SeedModels.IntentRow;
import com.trendee.workbench.model.SeedModels.MetricSnapshotRow;
import com.trendee.workbench.model.SeedModels.RecoveryFixtureRow;
import com.trendee.workbench.model.SeedModels.TaskAttemptRow;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;

// SQL 在 resources/mapper/TaskQueryMapper.xml。当前数据量小，整表查回 Service 聚合；
// 任务上规模后这里要改成带条件的分页/聚合查询。
@Mapper
public interface TaskQueryMapper {

    List<ExpectedTaskRow> findAllExpectedTasks();

    List<TaskAttemptRow> findAllAttempts();

    List<CollectionRecordRow> findAllCaptures();

    List<AnalysisResultRow> findAllAnalyses();

    List<AssetRow> findAllAssets();

    List<IntentRow> findAllIntents();

    List<MetricSnapshotRow> findAllMetricSnapshots();

    List<RecoveryFixtureRow> findAllRecoveryFixtures();
}
