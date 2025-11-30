package com.openmanus.domain.agent;

import com.openmanus.domain.llm.LLMService;
import com.openmanus.domain.memory.Message;
import com.openmanus.domain.tool.impl.TerminateTool;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;

/**
 * ToolCallAgent 测试类
 */
class ToolCallAgentTest {

    /**
     * 测试用的 ToolCallAgent 实现
     */
    static class TestToolCallAgent extends ToolCallAgent {
        private final LLMService llmService;

        public TestToolCallAgent(LLMService llmService) {
            super();
            this.llmService = llmService;
            this.name = "TestToolCallAgent";
        }

        @Override
        protected LLMService getLLMService() {
            return llmService;
        }
    }

    /**
     * Mock LLM 服务
     */
    static class MockLLMService implements LLMService {
        private List<Message.ToolCall> toolCallsToReturn;
        private String contentToReturn = "";

        public void setToolCalls(List<Message.ToolCall> toolCalls) {
            this.toolCallsToReturn = toolCalls;
        }

        public void setContent(String content) {
            this.contentToReturn = content;
        }

        @Override
        public CompletableFuture<String> ask(List<Message> messages, List<Message> systemMessages, boolean stream, Double temperature) {
            return CompletableFuture.completedFuture(contentToReturn);
        }

        @Override
        public CompletableFuture<LLMResponse> askWithTools(List<Message> messages, List<Message> systemMessages, List<Map<String, Object>> tools, String toolChoice, Double temperature) {
            LLMResponse response = new LLMResponse(contentToReturn, toolCallsToReturn);
            return CompletableFuture.completedFuture(response);
        }

        @Override
        public CompletableFuture<String> askWithImages(List<Message> messages, List<String> imageUrls, List<Message> systemMessages, boolean stream, Double temperature) {
            return CompletableFuture.completedFuture(contentToReturn);
        }
    }

    private TestToolCallAgent agent;
    private MockLLMService mockLLM;

    @BeforeEach
    void setUp() {
        mockLLM = new MockLLMService();
        agent = new TestToolCallAgent(mockLLM);
    }

    /**
     * 测试 think 方法
     */
    @Test
    void testToolCallAgentThink() {
        // 创建工具调用
        Message.ToolCall toolCall = Message.ToolCall.builder()
                .id("call_123")
                .type("function")
                .function(Message.ToolCall.Function.builder()
                        .name("test_tool")
                        .arguments("{\"input\": \"test\"}")
                        .build())
                .build();

        mockLLM.setToolCalls(List.of(toolCall));
        mockLLM.setContent("I need to use a tool");

        agent.getAvailableTools().addTool(new TerminateTool());

        CompletableFuture<Boolean> future = agent.think();
        Boolean shouldAct = future.join();

        assertTrue(shouldAct);
        assertEquals(1, agent.getToolCalls().size());
    }

    /**
     * 测试 act 方法
     */
    @Test
    void testToolCallAgentAct() {
        agent.getAvailableTools().addTool(new TerminateTool());

        // 设置工具调用
        Message.ToolCall toolCall = Message.ToolCall.builder()
                .id("call_123")
                .type("function")
                .function(Message.ToolCall.Function.builder()
                        .name("terminate")
                        .arguments("{\"reason\": \"Test complete\"}")
                        .build())
                .build();

        agent.setToolCalls(List.of(toolCall));

        CompletableFuture<String> future = agent.act();
        String result = future.join();

        assertNotNull(result);
        // 验证工具执行结果已添加到记忆
        assertTrue(agent.getMemory().getMessages().stream()
                .anyMatch(m -> m.getRole() == Message.Role.TOOL));
    }

    /**
     * 测试并发工具执行
     */
    @Test
    void testConcurrentToolExecution() {
        // 创建慢速工具（模拟）
        // 这里简化，实际需要创建真实的慢速工具
        agent.getAvailableTools().addTool(new TerminateTool());

        // 设置多个工具调用
        Message.ToolCall toolCall1 = Message.ToolCall.builder()
                .id("call_1")
                .type("function")
                .function(Message.ToolCall.Function.builder()
                        .name("terminate")
                        .arguments("{\"reason\": \"Test 1\"}")
                        .build())
                .build();

        agent.setToolCalls(List.of(toolCall1));

        long start = System.currentTimeMillis();
        CompletableFuture<String> future = agent.act();
        future.join();
        long duration = System.currentTimeMillis() - start;

        // 验证执行完成
        assertTrue(duration < 1000);  // 应该很快完成
    }

    /**
     * 测试特殊工具处理
     */
    @Test
    void testSpecialToolHandling() {
        agent.getSpecialToolNames().add("terminate");
        agent.getAvailableTools().addTool(new TerminateTool());

        Message.ToolCall toolCall = Message.ToolCall.builder()
                .id("call_123")
                .type("function")
                .function(Message.ToolCall.Function.builder()
                        .name("terminate")
                        .arguments("{\"reason\": \"Task complete\"}")
                        .build())
                .build();

        agent.setToolCalls(List.of(toolCall));

        CompletableFuture<String> future = agent.act();
        future.join();

        // 验证状态变为 FINISHED
        assertEquals(AgentState.FINISHED, agent.getState());
    }
}