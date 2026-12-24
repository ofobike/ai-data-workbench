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

// SQL 在 resources/mapper/SeedMapper.xml；insert 用 foreach 多行 VALUES 批量写入。
@Mapper
public interface SeedMapper {

    // 调用顺序由 SeedImportService 控制，必须按外键依赖逆序删。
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

    void insertConnectors(@Param("list") List<ConnectorRow> rows);

    void insertAssets(@Param("list") List<AssetRow> rows);

    void insertIntents(@Param("list") List<IntentRow> rows);

    void insertExpectedTasks(@Param("list") List<ExpectedTaskRow> rows);

    void insertTaskAttempts(@Param("list") List<TaskAttemptRow> rows);

    void insertCollectionRecords(@Param("list") List<CollectionRecordRow> rows);

    // citation_urls/risk_flags 由 XML 中的 TypeHandler 转成 JSON 文本。
    void insertAnalysisResults(@Param("list") List<AnalysisResultRow> rows);

    void insertMetricSnapshots(@Param("list") List<MetricSnapshotRow> rows);

    void insertRecoveryFixtures(@Param("list") List<RecoveryFixtureRow> rows);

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
