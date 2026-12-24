package com.trendee.workbench.mapper;

import com.trendee.workbench.model.SeedModels.AnalysisResultRow;
import com.trendee.workbench.model.SeedModels.AssetRow;
import com.trendee.workbench.model.SeedModels.CollectionRecordRow;
import com.trendee.workbench.model.SeedModels.ConnectorRow;
import com.trendee.workbench.model.SeedModels.ExpectedTaskRow;
import com.trendee.workbench.model.SeedModels.IntentRow;
import com.trendee.workbench.model.SeedModels.MetricSnapshotRow;
import com.trendee.workbench.model.SeedModels.RecoveryFixtureRow;
import com.trendee.workbench.model.SeedModels.TaskAttemptRow;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 种子数据与运行态清理 Mapper，SQL 全部定义在 resources/mapper/SeedMapper.xml。
 * insert* 方法使用 MySQL 多行 VALUES + foreach 批量写入，配合 rewriteBatchedStatements 提高导入速度。
 */
@Mapper
public interface SeedMapper {

    /** 以下 delete* 按外键依赖逆序清空种子表与运行态表，具体顺序由 SeedImportService 控制。 */
    int deleteInspectionAnomalies();

    int deleteInspectionRuns();

    int deleteRecoveryActions();

    int deleteAnalysisJobs();

    int deleteAnalysisResults();

    int deleteCollectionRecords();

    int deleteTaskAttempts();

    int deleteRecoveryFixtures();

    int deleteMetricSnapshots();

    int deleteExpectedTasks();

    int deleteIntents();

    int deleteAssets();

    int deleteConnectors();

    /** 以下 insert* 对应 XML 中的 foreach 多行 INSERT；空集合由 Service 跳过。 */
    void insertConnectors(@Param("list") List<ConnectorRow> rows);

    void insertAssets(@Param("list") List<AssetRow> rows);

    void insertIntents(@Param("list") List<IntentRow> rows);

    void insertExpectedTasks(@Param("list") List<ExpectedTaskRow> rows);

    void insertTaskAttempts(@Param("list") List<TaskAttemptRow> rows);

    void insertCollectionRecords(@Param("list") List<CollectionRecordRow> rows);

    /** citation_urls/risk_flags 在 XML 中通过 JacksonStringListTypeHandler 写入 JSON 文本。 */
    void insertAnalysisResults(@Param("list") List<AnalysisResultRow> rows);

    void insertMetricSnapshots(@Param("list") List<MetricSnapshotRow> rows);

    void insertRecoveryFixtures(@Param("list") List<RecoveryFixtureRow> rows);

    /** 以下 count* 用于导入结果校验与 /api/health。 */
    int countConnectors();

    int countAssets();

    int countIntents();

    long countExpectedTasks();

    int countTaskAttempts();

    int countCollectionRecords();

    int countAnalysisResults();

    int countMetricSnapshots();

    int countRecoveryFixtures();
}
