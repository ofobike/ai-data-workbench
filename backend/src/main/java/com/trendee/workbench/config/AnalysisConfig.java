package com.trendee.workbench.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.trendee.workbench.model.AnalysisMode;
import com.trendee.workbench.service.analysis.AnswerAnalyzer;
import com.trendee.workbench.service.analysis.LiveAnswerAnalyzer;
import com.trendee.workbench.service.analysis.MockAnswerAnalyzer;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.openai.OpenAiChatModel;
import java.time.Duration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 根据 app.analysis.mode 创建唯一的 AnswerAnalyzer：
 * - mock：不联网、结果可复现；
 * - live：使用 LangChain4j OpenAiChatModel 接 OpenAI 兼容端点，缺少 api-key 时启动即失败。
 */
@Configuration
public class AnalysisConfig {

    @Bean
    public AnswerAnalyzer answerAnalyzer(AppProperties appProperties, ObjectMapper objectMapper) {
        AppProperties.Analysis config = appProperties.getAnalysis();
        AnalysisMode mode = AnalysisMode.from(config.getMode());
        if (mode == AnalysisMode.LIVE) {
            if (config.getApiKey() == null || config.getApiKey().isBlank()) {
                throw new IllegalStateException(
                        "LIVE 分析模式必须配置 APP_ANALYSIS_API_KEY；没有可用密钥时请设置 APP_ANALYSIS_MODE=mock");
            }
            // LangChain4j Builder：baseUrl 指向任意 OpenAI 兼容服务，timeout/maxRetries 防止模型调用长时间挂起
            ChatModel chatModel = OpenAiChatModel.builder()
                    .baseUrl(config.getBaseUrl())
                    .apiKey(config.getApiKey())
                    .modelName(config.getModelName())
                    .temperature(config.getTemperature())
                    .timeout(Duration.ofSeconds(Math.max(1, config.getTimeoutSeconds())))
                    .maxRetries(Math.max(0, config.getMaxRetries()))
                    .build();
            return new LiveAnswerAnalyzer(chatModel, objectMapper, mode, config.getModelName());
        }
        return new MockAnswerAnalyzer(mode);
    }
}
