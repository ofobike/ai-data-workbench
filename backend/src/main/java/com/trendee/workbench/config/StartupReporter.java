package com.trendee.workbench.config;

import com.trendee.workbench.service.analysis.AnswerAnalyzer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * 启动后输出关键运行信息（profile、分析模式、模型名、日志目录），
 * 便于确认当前运行环境，同时不泄露数据库密码与 API Key。
 */
@Component
public class StartupReporter implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(StartupReporter.class);

    private final Environment environment;
    private final AnswerAnalyzer answerAnalyzer;

    public StartupReporter(Environment environment, AnswerAnalyzer answerAnalyzer) {
        this.environment = environment;
        this.answerAnalyzer = answerAnalyzer;
    }

    @Override
    public void run(ApplicationArguments args) {
        String profiles = String.join(",", environment.getActiveProfiles());
        String analysisMode = answerAnalyzer.mode().name();
        String modelName = answerAnalyzer.modelName();
        String logDir = environment.getProperty("logging.file.path", "./logs");
        log.info("启动信息：当前环境=[{}]，分析模式={}，模型={}，日志目录={}",
                profiles, analysisMode, modelName, logDir);
    }
}
