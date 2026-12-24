package com.trendee.workbench.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

// app.* 配置项：seed 导入和 Mock/Live 分析模式。
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    // 种子数据路径，支持 classpath:/file:。
    private String seedPath = "classpath:seed/seed_all.json";
    // 启动时库为空就自动导入 seed。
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

    public boolean isLiveAnalysis() {
        return "live".equalsIgnoreCase(analysis.getMode());
    }

    // 分析模式配置；Mock 不需要外网，Live 走 OpenAI 兼容接口。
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
