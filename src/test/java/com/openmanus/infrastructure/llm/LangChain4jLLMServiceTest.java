package com.openmanus.infrastructure.llm;

import com.openmanus.domain.llm.LLMService;
import com.openmanus.domain.memory.Message;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * LangChain4jLLMService 测试类
 */
class LangChain4jLLMServiceTest {

    private LLMService llmService;
    private String apiKey;
    private String baseUrl;
    private String model;

    @BeforeEach
    void setUp() {
        apiKey = System.getenv("OPENMANUS_LLM_API_KEY");
        if (apiKey == null || apiKey.isEmpty()) {
            apiKey = "test-api-key-for-testing-only";
        }
        baseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1";
        model = "qwen-max";

        llmService = new LangChain4jLLMService(
                apiKey,
                model,
                baseUrl,
                "openai",
                4096,
                0.0
        );
    }

    /**
     * 测试普通对话
     */
    @Test
    void testLLMServiceAsk() {
        System.out.println("=== 开始测试普通对话 ===");

        List<Message> messages = List.of(
                Message.userMessage("你好你是什么模型, 2+2等于几?")
        );

        try {
            CompletableFuture<String> future = llmService.ask(messages, null, false, 0.0);
            String response = future.get(30, TimeUnit.SECONDS);

            System.out.println("LLM 回复: " + response);

            assertNotNull(response);
            assertFalse(response.isEmpty());
            assertTrue(response.contains("4") || response.toLowerCase().contains("four"));

        } catch (Exception e) {
            fail("测试执行异常: " + e.getMessage());
        }
    }

    /**
     * 测试带系统消息的对话
     */
    @Test
    void testLLMServiceAskWithSystemMessage() {
        System.out.println("=== 开始测试带系统消息的对话 ===");

        List<Message> messages = List.of(
                Message.userMessage("你好你是什么模型, 西北大学怎么样？")
        );
        List<Message> systemMessages = List.of(
                Message.systemMessage("你是一个高校工作者，精通各个学校的长处和历史，请认真回答")
        );

        try {
            CompletableFuture<String> future = llmService.ask(messages, systemMessages, false, 0.0);
            String response = future.get(30, TimeUnit.SECONDS);

            System.out.println("LLM 回复: " + response);

            assertNotNull(response);
            assertTrue(response.contains("西北大学") || response.contains("西安"),
                    "回复内容应该包含'西北大学'或'西安'");
        } catch (Exception e) {
            fail("测试执行异常: " + e.getMessage());
        }
    }

    /**
     * 测试工具调用
     */
    @Test
    void testLLMServiceAskWithTools() {
        System.out.println("=== 开始测试工具调用 ===");

        List<Message> messages = List.of(
                Message.userMessage("西安的天气怎么样？")
        );

        // 创建测试工具定义
        Map<String, Object> weatherTool = Map.of(
                "type", "function",
                "function", Map.of(
                        "name", "get_weather",
                        "description", "获取某个城市的天气",
                        "parameters", Map.of(
                                "type", "object",
                                "properties", Map.of(
                                        "location", Map.of(
                                                "type", "string",
                                                "description", "城市名称"
                                        )
                                ),
                                "required", List.of("位置坐标")
                        )
                )
        );

        try {
            CompletableFuture<LLMService.LLMResponse> future = llmService.askWithTools(
                    messages,
                    null,
                    List.of(weatherTool),
                    "auto",
                    0.0
            );

            LLMService.LLMResponse response = future.get(30, TimeUnit.SECONDS);

            System.out.println("LLM原始回复内容: " + response.getContent());

            List<Message.ToolCall> toolCalls = response.getToolCalls(); // 假设你的LLMResponse有这个getter

            if (toolCalls != null && !toolCalls.isEmpty()) {
                System.out.println("成功触发工具调用！");
                for (Message.ToolCall call : toolCalls) {
                    System.out.println("--------------------------------");
                    System.out.println("工具名称 (Name): " + call.getFunction().getName());
                    System.out.println("工具参数 (Args): " + call.getFunction().getArguments());
                    System.out.println("工具 ID  (ID)  : " + call.getId());
                }
            } else {
                System.out.println("未触发工具调用，仅返回了文本。");
            }

            assertNotNull(response);
            System.out.println("LLM Response对象: " + response);

        } catch (Exception e) {
            fail("测试执行异常: " + e.getMessage());
        }
    }

    /**
     * 测试异常处理 (故意使用错误的 Key)
     */
    @Test
    void testLLMServiceErrorHandling() {
        System.out.println("=== 开始测试异常处理 ===");

        // 使用无效的 API Key
        LLMService invalidService = new LangChain4jLLMService(
                "invalid-key-123456", // 故意错误的Key
                "gpt-4o-mini",
                "https://api.openai.com/v1",
                "openai",
                4096,
                0.0
        );

        List<Message> messages = List.of(Message.userMessage("Test"));

        CompletableFuture<String> future = invalidService.ask(messages, null, false, 0.0);

        assertThrows(CompletionException.class, () -> {
            future.join();
        });

        System.out.println("成功捕获到预期的异常");
    }
}