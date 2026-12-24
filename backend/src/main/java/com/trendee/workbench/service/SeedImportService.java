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

// 导入 seed_all.json：先校验，再在单事务里清空并重写业务表；synchronized 防止并发导入交替写。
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

    // 校验失败不会改库；先清空再写入，重复调用结果一致。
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

    // 删除顺序和建表的外键依赖相反，SQL 在 SeedMapper.xml。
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

    // 空集合直接跳过，避免 foreach 拼出不完整的 INSERT。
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

    // 导入结果里的表行数，演示时用于和 manifest 对一下。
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

    // 支持 classpath:/file: 路径，读不到或解析失败统一转 400。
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
