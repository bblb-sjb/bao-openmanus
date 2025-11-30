package com.openmanus.infrastructure.config;

import lombok.Data;
import lombok.Getter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * OpenManus 配置类
 */
@Data
@ConfigurationProperties(prefix = "openmanus")
public class OpenManusConfig {

    /**
     * LLM 配置
     */
    @Data
    public static class LLMConfig {
        private String provider = "openai";
        private String apiKey;  // 必须通过配置文件或环境变量设置
        private String model = "qwen-max";
        private String baseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1";
        private Integer maxTokens = 4096;
        private Double temperature = 0.0;

        /**
         * Vision 模型配置
         * 用于处理图像相关的任务
         */
        @Data
        public static class VisionConfig {
            private String provider = "openai";
            private String apiKey;  // 必须通过配置文件或环境变量设置
            private String model = "qwen-max";
            private String baseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1";
            private Integer maxTokens = 4096;
            private Double temperature = 0.0;
        }

        private VisionConfig vision;
    }

    /**
     * 浏览器配置
     */
    @Data
    public static class BrowserConfig {
        private Boolean headless = false;
        private Boolean disableSecurity = true;
        private Integer maxContentLength = 2000;
    }

    /**
     * Agent 配置
     */
    @Data
    @Getter
    public static class AgentConfig {
        private Integer maxSteps = 20;
        private String workspaceRoot = "./workspace";
    }

    private LLMConfig llm = new LLMConfig();
    private BrowserConfig browser = new BrowserConfig();
    private AgentConfig agent = new AgentConfig();
}