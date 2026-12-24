package com.trendee.workbench.config;

import com.trendee.workbench.dto.ApiDtos.ImportResult;
import com.trendee.workbench.mapper.SeedMapper;
import com.trendee.workbench.service.SeedImportService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * 可选启动任务：APP_AUTO_IMPORT=true 且库中无 expected_tasks 时自动导入内置 seed。
 * 默认关闭，仍保留管理员接口 POST /api/admin/import-seed 供页面一键触发。
 */
@Component
@ConditionalOnProperty(prefix = "app", name = "auto-import", havingValue = "true")
public class SeedAutoImportRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SeedAutoImportRunner.class);

    private final SeedMapper seedMapper;
    private final SeedImportService seedImportService;

    public SeedAutoImportRunner(SeedMapper seedMapper, SeedImportService seedImportService) {
        this.seedMapper = seedMapper;
        this.seedImportService = seedImportService;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (seedMapper.countExpectedTasks() == 0) {
            ImportResult result = seedImportService.importSeed();
            log.info("启动时自动导入种子数据完成，各表行数：{}", result.tables());
        }
    }
}
