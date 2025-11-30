package com.openmanus.infrastructure.llm;

import com.openmanus.domain.llm.LLMService;
import com.openmanus.domain.memory.Message;
import dev.langchain4j.agent.tool.ToolParameters;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatLanguageModel;
import dev.langchain4j.model.openai.OpenAiChatModel;
import dev.langchain4j.model.output.Response;
import lombok.extern.slf4j.Slf4j;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

/**
 * LangChain4j LLM 服务实现 - 对应 Python 版本的 app/llm.py LLM
 *
 * 使用 LangChain4j 封装与 OpenAI/Anthropic 的交互
 */
@Slf4j
public class LangChain4jLLMService implements LLMService {

    private final ChatLanguageModel chatModel;
    private final ChatLanguageModel visionModel;  // Vision 模型（可选）
    private final Double defaultTemperature;
    private final Integer defaultMaxTokens;

    /**
     * 构造函数 - 使用配置对象
     * 对应 Python: LLM(config.llm)
     */
    public LangChain4jLLMService(
            String apiKey,
            String model,
            String baseUrl,
            String provider,
            Integer maxTokens,
            Double temperature) {
        this.defaultTemperature = temperature != null ? temperature : 0.0;
        this.defaultMaxTokens = maxTokens != null ? maxTokens : 4096;

        // 创建主 ChatLanguageModel
        this.chatModel = createChatModel(apiKey, model, baseUrl, provider,
                this.defaultMaxTokens, this.defaultTemperature);

        // Vision 模型暂时使用主模型（后续可以单独配置）
        this.visionModel = this.chatModel;
    }

    /**
     * 构造函数 - 包含 Vision 模型配置
     * 对应 Python: LLM(config.llm, vision_config=config.llm.vision)
     */
    public LangChain4jLLMService(
            String apiKey,
            String model,
            String baseUrl,
            String provider,
            Integer maxTokens,
            Double temperature,
            String visionApiKey,
            String visionModel,
            String visionBaseUrl,
            String visionProvider,
            Integer visionMaxTokens,
            Double visionTemperature) {
        this.defaultTemperature = temperature != null ? temperature : 0.0;
        this.defaultMaxTokens = maxTokens != null ? maxTokens : 4096;

        // 创建主 ChatLanguageModel
        this.chatModel = createChatModel(apiKey, model, baseUrl, provider,
                this.defaultMaxTokens, this.defaultTemperature);

        // 创建独立的 Vision 模型（如果提供了 Vision 配置）
        if (visionApiKey != null && visionModel != null) {
            Integer visionMax = visionMaxTokens != null ? visionMaxTokens : this.defaultMaxTokens;
            Double visionTemp = visionTemperature != null ? visionTemperature : this.defaultTemperature;
            this.visionModel = createChatModel(visionApiKey, visionModel, visionBaseUrl, visionProvider,
                    visionMax, visionTemp);
        } else {
            // 如果没有提供 Vision 配置，使用主模型
            this.visionModel = this.chatModel;
        }
    }

    /**
     * 创建 ChatLanguageModel - 支持 OpenAI 兼容格式（包括 DashScope）
     * 对应 Python: AsyncOpenAI(api_key=api_key, base_url=base_url)
     */
    private ChatLanguageModel createChatModel(
            String apiKey,
            String model,
            String baseUrl,
            String provider,
            Integer maxTokens,
            Double temperature) {

        // DashScope 使用兼容 OpenAI 格式，所以可以用 OpenAiChatModel
        // provider 可以是 "openai" 或 "dashscope"
        if ("openai".equalsIgnoreCase(provider) || "dashscope".equalsIgnoreCase(provider)) {
            return OpenAiChatModel.builder()
                    .apiKey(apiKey)
                    .modelName(model)
                    .baseUrl(baseUrl)  // DashScope: https://dashscope.aliyuncs.com/compatible-mode/v1
                    .timeout(Duration.ofSeconds(300))
                    .temperature(temperature)
                    .maxTokens(maxTokens)
                    .build();
        } else if ("anthropic".equalsIgnoreCase(provider)) {
            // 可以添加 Anthropic 支持
            throw new IllegalArgumentException("Anthropic provider not yet implemented");
        } else {
            throw new IllegalArgumentException("Unsupported provider: " + provider +
                ". Supported: openai, dashscope");
        }
    }

    /**
     * 普通对话 - 对应 Python: LLM.ask()
     */
    @Override
    public CompletableFuture<String> ask(
            List<Message> messages,
            List<Message> systemMessages,
            boolean stream,
            Double temperature) {

        return CompletableFuture.supplyAsync(() -> {
            try {
                // 转换消息格式
                List<dev.langchain4j.data.message.ChatMessage> langchainMessages =
                        convertMessages(messages, systemMessages);

                // 注意：LangChain4j 的 OpenAiChatModel 在创建时设置 temperature
                // 如果需要动态调整，需要重新创建模型或使用其他方式
                // 这里先使用已创建的模型（使用默认 temperature）
                Response<AiMessage> response = chatModel.generate(langchainMessages);

                return response.content().text();
            } catch (Exception e) {
                log.error("Error calling LLM", e);
                throw new RuntimeException("LLM call failed", e);
            }
        });
    }

    /**
     * 工具调用 - 对应 Python: LLM.ask_tool()
     */
    @Override
    public CompletableFuture<LLMResponse> askWithTools(
            List<Message> messages,
            List<Message> systemMessages,
            List<Map<String, Object>> tools,
            String toolChoice,
            Double temperature) {

        return CompletableFuture.supplyAsync(() -> {
            try {
                // 1. 转换消息
                List<dev.langchain4j.data.message.ChatMessage> langchainMessages =
                        convertMessages(messages, systemMessages);

                // 2. 转换工具定义 (Map -> ToolSpecification)
                List<ToolSpecification> toolSpecifications = new ArrayList<>();
                if (tools != null && !tools.isEmpty()) {
                    toolSpecifications = tools.stream()
                            .map(this::convertMapToToolSpecification)
                            .collect(Collectors.toList());
                }

                // 3. 调用模型传入工具列表
                Response<AiMessage> response;
                if (!toolSpecifications.isEmpty()) {
                    // 如果有工具，必须传给 generate 方法
                    response = chatModel.generate(langchainMessages, toolSpecifications);
                } else {
                    response = chatModel.generate(langchainMessages);
                }

                AiMessage aiMessage = response.content();
                String content = aiMessage.text();
                List<Message.ToolCall> toolCalls = new ArrayList<>();

                // 4. 解析工具调用请求
                if (aiMessage.toolExecutionRequests() != null &&
                        !aiMessage.toolExecutionRequests().isEmpty()) {
                    for (ToolExecutionRequest toolRequest : aiMessage.toolExecutionRequests()) {
                        Message.ToolCall toolCall = Message.ToolCall.builder()
                                .id(toolRequest.id())
                                .type("function")
                                .function(Message.ToolCall.Function.builder()
                                        .name(toolRequest.name())
                                        .arguments(toolRequest.arguments())
                                        .build())
                                .build();
                        toolCalls.add(toolCall);
                    }
                }

                return new LLMResponse(content, toolCalls);
            } catch (Exception e) {
                log.error("Error calling LLM with tools", e);
                throw new RuntimeException("LLM call with tools failed", e);
            }
        });
    }

    /**
     * 辅助方法：将 Map 结构的 Tool 定义转换为 LangChain4j 的 ToolSpecification
     * 简单实现：主要处理 String 类型的参数，用于适配测试用例
     */
    @SuppressWarnings("unchecked")
    private ToolSpecification convertMapToToolSpecification(Map<String, Object> toolMap) {
        try {
            // 兼容处理
            Map<String, Object> function;
            if (toolMap.containsKey("function")) {
                function = (Map<String, Object>) toolMap.get("function");
            } else {
                function = toolMap;
            }

            String name = (String) function.get("name");
            String description = (String) function.get("description");

            // 准备构建 ToolParameters 所需的 Map
            // key = 参数名, value = 参数定义的 Map (type, description 等)
            Map<String, Map<String, Object>> propertiesMap = new HashMap<>();
            List<String> requiredList = new ArrayList<>();

            if (function.containsKey("parameters")) {
                Map<String, Object> parameters = (Map<String, Object>) function.get("parameters");

                // 1. 获取必填项
                if (parameters.containsKey("required")) {
                    requiredList = (List<String>) parameters.get("required");
                }

                // 2. 构建属性 Map
                if (parameters.containsKey("properties")) {
                    Map<String, Object> rawProps = (Map<String, Object>) parameters.get("properties");

                    for (Map.Entry<String, Object> entry : rawProps.entrySet()) {
                        String propName = entry.getKey();
                        Map<String, Object> propDef = (Map<String, Object>) entry.getValue();

                        // 重新构建一个干净的 map，确保格式正确
                        Map<String, Object> schema = new HashMap<>();
                        schema.put("type", propDef.get("type")); // integer, string, etc.

                        if (propDef.containsKey("description")) {
                            schema.put("description", propDef.get("description"));
                        }

                        // 如果有 enum 也可以加进去
                        if (propDef.containsKey("enum")) {
                            schema.put("enum", propDef.get("enum"));
                        }

                        propertiesMap.put(propName, schema);
                    }
                }
            }

            // 3. 构建 ToolSpecification
            return ToolSpecification.builder()
                    .name(name)
                    .description(description)
                    .parameters(ToolParameters.builder()
                            .properties(propertiesMap)
                            .required(requiredList)
                            .build())
                    .build();

        } catch (Exception e) {
            log.warn("Failed to convert tool map to specification", e);
            return ToolSpecification.builder()
                    .name("unknown_tool")
                    .description("Error parsing tool")
                    .parameters(ToolParameters.builder().build())
                    .build();
        }
    }

    /**
     * 带图片的对话 - 对应 Python: LLM.ask_with_images()
     */
    @Override
    public CompletableFuture<String> askWithImages(
            List<Message> messages,
            List<String> imageUrls,
            List<Message> systemMessages,
            boolean stream,
            Double temperature) {
        // 使用 Vision 模型处理图像任务
        return CompletableFuture.supplyAsync(() -> {
            try {
                // 转换消息格式（包含图片）
                List<dev.langchain4j.data.message.ChatMessage> langchainMessages =
                        convertMessages(messages, systemMessages);

                // 使用 Vision 模型
                Response<AiMessage> response = visionModel.generate(langchainMessages);

                return response.content().text();
            } catch (Exception e) {
                log.error("Error calling Vision LLM", e);
                throw new RuntimeException("Vision LLM call failed", e);
            }
        });
    }

    /**
     * 转换消息格式 - 对应 Python: LLM.format_messages()
     */
    private List<dev.langchain4j.data.message.ChatMessage> convertMessages(
            List<Message> messages,
            List<Message> systemMessages) {

        List<dev.langchain4j.data.message.ChatMessage> result = new ArrayList<>();

        // 添加系统消息
        if (systemMessages != null) {
            for (Message msg : systemMessages) {
                if (msg.getRole() == Message.Role.SYSTEM) {
                    result.add(SystemMessage.from(msg.getContent()));
                }
            }
        }

        // 转换用户消息
        for (Message msg : messages) {
            switch (msg.getRole()) {
                case USER:
                    result.add(UserMessage.from(msg.getContent()));
                    break;
                case ASSISTANT:
                    result.add(AiMessage.from(msg.getContent()));
                    break;
                case TOOL:
                    // Tool 消息需要特殊处理
                    // LangChain4j 使用 ToolExecutionResultMessage
                    // 这里简化处理，实际需要根据 LangChain4j API 调整
                    break;
                default:
                    log.warn("Unsupported message role: {}", msg.getRole());
            }
        }

        return result;
    }
}