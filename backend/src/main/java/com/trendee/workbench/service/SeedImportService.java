package com.trendee.workbench.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.trendee.workbench.exception.BadRequestException;
import com.trendee.workbench.config.AppProperties;
import com.trendee.workbench.dto.ApiDtos.ImportResult;
import com.trendee.workbench.mapper.SeedMapper;
import com.trendee.workbench.model.SeedModels.SeedData;
import java.io.IOException;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 种子导入服务：读取 seed_all.json、执行校验、在单事务中通过 MyBatis Mapper 清空并写入全部种子表。
 * synchronized + 事务保证并发点击导入时不交错写数据。
 */
@Service
public class SeedImportService {

    private static final Logger log = LoggerFactory.getLogger(SeedImportService.class);

    private final ResourceLoader resourceLoader;
    private final ObjectMapper objectMapper;
    private final SeedValidator seedValidator;
    private final SeedMapper seedMapper;
    private final TransactionTemplate transactionTemplate;
    private final AppProperties appProperties;

    public SeedImportService(
            ResourceLoader resourceLoader,
            ObjectMapper objectMapper,
            SeedValidator seedValidator,
            SeedMapper seedMapper,
            PlatformTransactionManager transactionManager,
            AppProperties appProperties) {
        this.resourceLoader = resourceLoader;
        this.objectMapper = objectMapper;
        this.seedValidator = seedValidator;
        this.seedMapper = seedMapper;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.appProperties = appProperties;
    }

    /**
     * 一键导入。先完整反序列化并校验，再开启事务重置写入；
     * 校验失败不会触碰已有数据库内容，重复调用结果一致。
     */
    public synchronized ImportResult importSeed() {
        // 1. 读取并反序列化种子 JSON
        long started = System.currentTimeMillis();
        SeedData data = loadSeed();
        // 2. 全量校验（主键、外键、业务键、日期格式、版本唯一性）
        seedValidator.validate(data);
        // 3. 单事务内按外键依赖逆序清理并批量写入，任一步失败整体回滚
        transactionTemplate.executeWithoutResult(status -> {
            clearRuntimeAndSeedData();
            insertSeedData(data);
        });
        // 4. 汇总各表行数并返回导入结果
        Map<String, Integer> counts = counts();
        long expectedTasks = counts.getOrDefault("expected_tasks", 0);
        long durationMs = System.currentTimeMillis() - started;
        log.info("种子数据导入完成，耗时={}ms，各表行数：{}", durationMs, counts);
        return new ImportResult("IMPORTED", durationMs, counts, expectedTasks, expectedTasks > 0);
    }

    /** 按外键依赖逆序清空种子表与巡检/job/恢复等运行态表，SQL 位于 SeedMapper.xml。 */
    private void clearRuntimeAndSeedData() {
        seedMapper.deleteInspectionAnomalies();
        seedMapper.deleteInspectionRuns();
        seedMapper.deleteRecoveryActions();
        seedMapper.deleteAnalysisJobs();
        seedMapper.deleteAnalysisResults();
        seedMapper.deleteCollectionRecords();
        seedMapper.deleteTaskAttempts();
        seedMapper.deleteRecoveryFixtures();
        seedMapper.deleteMetricSnapshots();
        seedMapper.deleteExpectedTasks();
        seedMapper.deleteIntents();
        seedMapper.deleteAssets();
        seedMapper.deleteConnectors();
    }

    /** 按外键依赖顺序批量写入 9 张种子表；空集合跳过 foreach 批量 INSERT。 */
    private void insertSeedData(SeedData data) {
        if (!data.connectors().isEmpty()) {
            seedMapper.insertConnectors(data.connectors());
        }
        if (!data.assets().isEmpty()) {
            seedMapper.insertAssets(data.assets());
        }
        if (!data.intents().isEmpty()) {
            seedMapper.insertIntents(data.intents());
        }
        if (!data.expectedTasks().isEmpty()) {
            seedMapper.insertExpectedTasks(data.expectedTasks());
        }
        if (!data.taskAttempts().isEmpty()) {
            seedMapper.insertTaskAttempts(data.taskAttempts());
        }
        if (!data.collectionRecords().isEmpty()) {
            seedMapper.insertCollectionRecords(data.collectionRecords());
        }
        if (!data.analysisResults().isEmpty()) {
            seedMapper.insertAnalysisResults(data.analysisResults());
        }
        if (!data.metricSnapshots().isEmpty()) {
            seedMapper.insertMetricSnapshots(data.metricSnapshots());
        }
        if (!data.recoveryFixtures().isEmpty()) {
            seedMapper.insertRecoveryFixtures(data.recoveryFixtures());
        }
    }

    /** 返回 9 张种子表的最新行数，用于导入结果与 manifest 对照。 */
    private Map<String, Integer> counts() {
        Map<String, Integer> counts = new LinkedHashMap<>();
        counts.put("connectors", seedMapper.countConnectors());
        counts.put("assets", seedMapper.countAssets());
        counts.put("intents", seedMapper.countIntents());
        counts.put("expected_tasks", (int) seedMapper.countExpectedTasks());
        counts.put("task_attempts", seedMapper.countTaskAttempts());
        counts.put("collection_records", seedMapper.countCollectionRecords());
        counts.put("analysis_results", seedMapper.countAnalysisResults());
        counts.put("metric_snapshots", seedMapper.countMetricSnapshots());
        counts.put("recovery_fixtures", seedMapper.countRecoveryFixtures());
        return counts;
    }

    /** 从 classpath 或 file 路径读取种子 JSON；解析失败转为 400 业务异常。 */
    private SeedData loadSeed() {
        String seedPath = appProperties.getSeedPath();
        Resource resource = resourceLoader.getResource(seedPath);
        if (!resource.exists()) {
            throw new BadRequestException("种子文件不存在：" + seedPath);
        }
        try (InputStream inputStream = resource.getInputStream()) {
            SeedData data = objectMapper.readValue(inputStream, SeedData.class);
            if (data == null) {
                throw new BadRequestException("种子文件为空：" + seedPath);
            }
            return data;
        } catch (IOException ex) {
            throw new BadRequestException("解析种子文件失败 " + seedPath + "：" + ex.getMessage());
        }
    }
}
