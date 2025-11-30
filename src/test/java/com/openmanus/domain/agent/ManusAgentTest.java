package com.openmanus.domain.agent;

import com.openmanus.domain.llm.LLMService;
import com.openmanus.domain.memory.Message;
import com.openmanus.domain.tool.impl.BrowserTool;
import com.openmanus.domain.tool.impl.TerminateTool;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;

/**
 * ManusAgent 测试类
 */
class ManusAgentTest {

    /**
     * Mock LLM 服务
     * 可以根据消息内容返回合适的工具调用
     */
    static class MockLLMService implements LLMService {
        private int callCount = 0;
        
        public int getCallCount() {
            return callCount;
        }
        
        @Override
        public CompletableFuture<String> ask(List<Message> messages, List<Message> systemMessages, boolean stream, Double temperature) {
            return CompletableFuture.completedFuture("Mock response");
        }

        @Override
        public CompletableFuture<LLMService.LLMResponse> askWithTools(List<Message> messages, List<Message> systemMessages, List<Map<String, Object>> tools, String toolChoice, Double temperature) {
            callCount++;
            List<Message.ToolCall> toolCalls = new ArrayList<>();
            
            // 根据调用次数和消息内容决定返回什么
            // 第一次调用：返回浏览器工具调用
            if (callCount == 1) {
                Message.ToolCall browserCall = Message.ToolCall.builder()
                        .id("call_browser_1")
                        .type("function")
                        .function(Message.ToolCall.Function.builder()
                                .name("browser_use")
                                .arguments("{\"action\":\"go_to_url\",\"url\":\"https://example.com\"}")
                                .build())
                        .build();
                toolCalls.add(browserCall);
                return CompletableFuture.completedFuture(
                        new LLMService.LLMResponse("I'll navigate to example.com", toolCalls)
                );
            }
            // 第二次调用：返回提取内容工具调用
            else if (callCount == 2) {
                Message.ToolCall extractCall = Message.ToolCall.builder()
                        .id("call_browser_2")
                        .type("function")
                        .function(Message.ToolCall.Function.builder()
                                .name("browser_use")
                                .arguments("{\"action\":\"extract_content\",\"goal\":\"extract the page title\"}")
                                .build())
                        .build();
                toolCalls.add(extractCall);
                return CompletableFuture.completedFuture(
                        new LLMService.LLMResponse("I'll extract the page title", toolCalls)
                );
            }
            // 第三次调用：返回终止工具调用，结束任务
            else if (callCount == 3) {
                Message.ToolCall terminateCall = Message.ToolCall.builder()
                        .id("call_terminate_1")
                        .type("function")
                        .function(Message.ToolCall.Function.builder()
                                .name("terminate")
                                .arguments("{\"reason\":\"Task completed successfully\"}")
                                .build())
                        .build();
                toolCalls.add(terminateCall);
                return CompletableFuture.completedFuture(
                        new LLMService.LLMResponse("Task completed", toolCalls)
                );
            }
            // 后续调用：返回空工具调用，避免无限循环
            else {
                return CompletableFuture.completedFuture(
                        new LLMService.LLMResponse("No more actions needed", new ArrayList<>())
                );
            }
        }

        @Override
        public CompletableFuture<String> askWithImages(List<Message> messages, List<String> imageUrls, List<Message> systemMessages, boolean stream, Double temperature) {
            return CompletableFuture.completedFuture("Mock response");
        }
    }

    private ManusAgent agent;
    private MockLLMService mockLLM;

    @BeforeEach
    void setUp() {
        mockLLM = new MockLLMService();
        CompletableFuture<ManusAgent> future = ManusAgent.create(mockLLM, "./workspace");
        agent = future.join();

        agent.getAvailableTools().addTools(
                new BrowserTool(),
                new TerminateTool()
        );
    }

    /**
     * 测试 ManusAgent 创建
     */
    @Test
    void testManusAgentCreation() {
        assertNotNull(agent);
        assertEquals("Manus", agent.getName());
        assertNotNull(agent.getSystemPrompt());
        assertTrue(agent.getSystemPrompt().contains("OpenManus"));
    }

    /**
     * 测试工具添加
     */
    @Test
    void testManusAgentTools() {
        assertTrue(agent.getAvailableTools().hasTool("browser_use"));
        assertTrue(agent.getAvailableTools().hasTool("terminate"));
    }

    /**
     * 测试完整工作流
     * 
     * 注意：这个测试使用 Mock LLM 服务，模拟了完整的工具调用流程：
     * 1. 第一次调用：返回浏览器导航工具调用
     * 2. 第二次调用：返回内容提取工具调用
     * 3. 第三次调用：返回终止工具调用，结束任务
     */
    @Test
    void testManusAgentFullWorkflow() {
        String request = "Navigate to example.com and extract the title";

        CompletableFuture<String> future = agent.run(request);
        String result = future.join();

        assertNotNull(result);
        // 验证 Agent 执行了任务
        assertTrue(result.contains("Step") || result.contains("completed") || result.contains("Task"));
        
        // 验证 Agent 状态不是错误状态
        assertNotEquals(AgentState.ERROR, agent.getState());
        
        // 验证调用了 LLM（至少调用了3次：导航、提取、终止）
        assertTrue(mockLLM.callCount >= 3, "Expected at least 3 LLM calls");
    }
}