package com.trendee.workbench.controller;

import com.trendee.workbench.common.ApiResponse;
import com.trendee.workbench.config.AppProperties;
import com.trendee.workbench.dto.ApiDtos.HealthView;
import com.trendee.workbench.dto.ApiDtos.ImportResult;
import com.trendee.workbench.mapper.SeedMapper;
import com.trendee.workbench.service.SeedImportService;
import com.trendee.workbench.service.analysis.AnswerAnalyzer;
import java.util.Arrays;
import java.util.List;
import org.springframework.core.env.Environment;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 运维/管理接口：健康检查（含当前 profile）与一键导入测试数据。
 */
@RestController
@RequestMapping("/api")
public class AdminController {

    private final SeedMapper seedMapper;
    private final SeedImportService seedImportService;
    private final AnswerAnalyzer answerAnalyzer;
    private final AppProperties appProperties;
    private final Environment environment;

    public AdminController(SeedMapper seedMapper, SeedImportService seedImportService,
            AnswerAnalyzer answerAnalyzer, AppProperties appProperties, Environment environment) {
        this.seedMapper = seedMapper;
        this.seedImportService = seedImportService;
        this.answerAnalyzer = answerAnalyzer;
        this.appProperties = appProperties;
        this.environment = environment;
    }

    /**
     * 返回服务状态、当前分析模式、数据是否已加载与当前激活 profile。
     * 不返回数据库密码和模型 API Key。
     */
    @GetMapping("/health")
    public ApiResponse<HealthView> health() {
        long expectedTasks = seedMapper.countExpectedTasks();
        List<String> activeProfiles = Arrays.asList(environment.getActiveProfiles());
        HealthView view = new HealthView(
                "UP",
                "UP",
                expectedTasks > 0,
                expectedTasks,
                seedMapper.countConnectors(),
                answerAnalyzer.mode().name(),
                answerAnalyzer.modelName(),
                appProperties.getSeedPath(),
                activeProfiles);
        return ApiResponse.ok(view);
    }

    /**
     * 幂等重置并导入种子数据；重复调用会清空运行态表后重新写入，不会产生重复行。
     */
    @PostMapping("/admin/import-seed")
    public ApiResponse<ImportResult> importSeed() {
        return ApiResponse.ok(seedImportService.importSeed());
    }
}
