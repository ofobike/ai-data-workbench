package com.trendee.workbench.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * app.* 业务配置绑定类。
 * seedPath/autoImport 控制测试数据导入；analysis.* 控制 Mock/Live 解析模式。
 * 环境相关属性统一由 spring.profiles.active 对应的 application-{profile}.yml 提供。
 */
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    /** 种子数据位置，支持 classpath: 或 file: 前缀。 */
    private String seedPath = "classpath:seed/seed_all.json";
    /** 是否在启动时且数据库为空时自动导入种子数据。 */
    private boolean autoImport = false;
    private Analysis analysis = new Analysis();

    public String getSeedPath() {
        return seedPath;
    }

    public void setSeedPath(String seedPath) {
        this.seedPath = seedPath;
    }

    public boolean isAutoImport() {
        return autoImport;
    }

    public void setAutoImport(boolean autoImport) {
        this.autoImport = autoImport;
    }

    public Analysis getAnalysis() {
        return analysis;
    }

    public void setAnalysis(Analysis analysis) {
        this.analysis = analysis;
    }

    /** 当前是否配置为 Live 模型模式（仅支持 mock/live 两种值）。 */
    public boolean isLiveAnalysis() {
        return "live".equalsIgnoreCase(analysis.getMode());
    }

    /** AI 分析相关配置：Mock 不依赖外部网络，Live 走 LangChain4j 的 OpenAI 兼容协议。 */
    public static class Analysis {

        private String mode = "mock";
        private String baseUrl = "https://api.openai.com/v1";
        private String apiKey = "";
        private String modelName = "gpt-4o-mini";
        private int timeoutSeconds = 60;
        private int maxRetries = 1;
        private double temperature = 0.0;

        public String getMode() {
            return mode;
        }

        public void setMode(String mode) {
            this.mode = mode;
        }

        public String getBaseUrl() {
            return baseUrl;
        }

        public void setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
        }

        public String getApiKey() {
            return apiKey;
        }

        public void setApiKey(String apiKey) {
            this.apiKey = apiKey;
        }

        public String getModelName() {
            return modelName;
        }

        public void setModelName(String modelName) {
            this.modelName = modelName;
        }

        public int getTimeoutSeconds() {
            return timeoutSeconds;
        }

        public void setTimeoutSeconds(int timeoutSeconds) {
            this.timeoutSeconds = timeoutSeconds;
        }

        public int getMaxRetries() {
            return maxRetries;
        }

        public void setMaxRetries(int maxRetries) {
            this.maxRetries = maxRetries;
        }

        public double getTemperature() {
            return temperature;
        }

        public void setTemperature(double temperature) {
            this.temperature = temperature;
        }
    }
}
