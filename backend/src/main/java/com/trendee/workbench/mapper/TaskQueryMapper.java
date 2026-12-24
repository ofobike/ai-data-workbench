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

/**
 * 任务事实只读查询 Mapper，SQL 与 resultMap 定义在 resources/mapper/TaskQueryMapper.xml。
 * 当前种子规模较小，按整表查询后在 Service 内存聚合；十万级任务应改为分页/聚合 SQL。
 */
@Mapper
public interface TaskQueryMapper {

    /** 应有任务全集，按 task_key 排序。 */
    List<ExpectedTaskRow> findAllExpectedTasks();

    /** 执行尝试全集，按 task_key + attempt_no 排序，Service 取最大 attempt_no 为最新。 */
    List<TaskAttemptRow> findAllAttempts();

    /** 原始回答全集，按 captured_at 升序。 */
    List<CollectionRecordRow> findAllCaptures();

    /** 结构化分析结果全集，按 result_version 升序；JSON 字段由 TypeHandler 转 List&lt;String&gt;。 */
    List<AnalysisResultRow> findAllAnalyses();

    /** 资产全集，用于筛选维度、任务详情与搜索。 */
    List<AssetRow> findAllAssets();

    /** 用户意图全集。 */
    List<IntentRow> findAllIntents();

    /** 聚合快照全集，供巡检做统计一致性核对。 */
    List<MetricSnapshotRow> findAllMetricSnapshots();

    /** 离线补采输入全集，供恢复流程按 task_key 选择。 */
    List<RecoveryFixtureRow> findAllRecoveryFixtures();
}
