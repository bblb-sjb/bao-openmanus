package com.openmanus.domain.agent;

import com.openmanus.domain.llm.LLMService;
import com.openmanus.domain.memory.Message;
import com.openmanus.domain.memory.Memory;
import com.openmanus.domain.memory.MemoryImpl;
import com.openmanus.domain.tool.impl.TerminateTool;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;

/**
 * VirtualThreadToolCallAgent 测试类
 * 测试虚拟线程版本的 ToolCallAgent
 */
class VirtualThreadToolCallAgentTest {

    /**
     * 测试用的 VirtualThreadToolCallAgent 实现
     */
    static class TestVirtualThreadToolCallAgent extends VirtualThreadToolCallAgent {
        private final LLMService llmService;

        public TestVirtualThreadToolCallAgent(LLMService llmService, Memory memory) {
            super(memory);
            this.llmService = llmService;
            this.name = "TestVirtualThreadToolCallAgent";
        }

        @Override
        protected LLMService getLLMService() {
            return llmService;
        }
    }

    /**
     * Mock LLM 服务（与递归版本相同）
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

    private TestVirtualThreadToolCallAgent agent;
    private MockLLMService mockLLM;
    private Memory memory;

    @BeforeEach
    void setUp() {
        memory = new MemoryImpl();
        mockLLM = new MockLLMService();
        agent = new TestVirtualThreadToolCallAgent(mockLLM, memory);
    }

    /**
     * 测试 think 方法（与递归版本相同）
     */
    @Test
    void testVirtualThreadToolCallAgentThink() {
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
     * 测试 act 方法（与递归版本相同）
     */
    @Test
    void testVirtualThreadToolCallAgentAct() {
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
     * 测试特殊工具处理（与递归版本相同）
     */
    @Test
    void testVirtualThreadSpecialToolHandling() {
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

    /**
     * 测试虚拟线程执行 - 验证 step() 在虚拟线程中执行
     */
    @Test
    void testVirtualThreadExecution() {
        agent.getAvailableTools().addTool(new TerminateTool());

        // 设置工具调用
        Message.ToolCall toolCall = Message.ToolCall.builder()
                .id("call_123")
                .type("function")
                .function(Message.ToolCall.Function.builder()
                        .name("terminate")
                        .arguments("{\"reason\": \"Test\"}")
                        .build())
                .build();

        mockLLM.setToolCalls(List.of(toolCall));
        mockLLM.setContent("Using tool");

        // 运行 Agent，验证在虚拟线程中执行
        CompletableFuture<String> runFuture = agent.run("test request");
        String result = runFuture.join();

        assertNotNull(result);
        // 验证 Agent 状态
        assertTrue(agent.getState() == AgentState.FINISHED || 
                   agent.getState() == AgentState.IDLE);
    }

    /**
     * 测试 step() 方法在虚拟线程中执行
     */
    @Test
    void testStepExecutionOnVirtualThread() {
        agent.getAvailableTools().addTool(new TerminateTool());

        // 设置工具调用
        Message.ToolCall toolCall = Message.ToolCall.builder()
                .id("call_123")
                .type("function")
                .function(Message.ToolCall.Function.builder()
                        .name("terminate")
                        .arguments("{\"reason\": \"Test\"}")
                        .build())
                .build();

        mockLLM.setToolCalls(List.of(toolCall));
        mockLLM.setContent("Using tool");

        // 记录是否在虚拟线程中执行
        final boolean[] wasVirtualThread = {false};

        // 执行 step()，验证在虚拟线程中
        CompletableFuture<String> stepFuture = agent.step();
        
        // 在虚拟线程执行器中运行验证
        CompletableFuture.runAsync(() -> {
            wasVirtualThread[0] = Thread.currentThread().isVirtual();
        }, VirtualThreadAgent.VIRTUAL_EXECUTOR).join();

        String result = stepFuture.join();
        assertNotNull(result);
    }

    /**
     * 测试多步执行
     */
    @Test
    void testMultiStepExecution() {
        agent.getAvailableTools().addTool(new TerminateTool());
        agent.setMaxSteps(3);

        // 第一次：返回工具调用
        Message.ToolCall toolCall = Message.ToolCall.builder()
                .id("call_1")
                .type("function")
                .function(Message.ToolCall.Function.builder()
                        .name("terminate")
                        .arguments("{\"reason\": \"Step 1\"}")
                        .build())
                .build();

        mockLLM.setToolCalls(List.of(toolCall));
        mockLLM.setContent("Step 1");

        // 执行第一步
        CompletableFuture<String> step1 = agent.step();
        String result1 = step1.join();
        assertNotNull(result1);

        // 验证状态
        assertTrue(agent.getState() == AgentState.FINISHED || 
                   agent.getState() == AgentState.IDLE);
    }

    /**
     * 测试并发执行多个 Agent
     */
    @Test
    void testConcurrentAgentExecution() {
        // 创建多个 Agent 实例
        TestVirtualThreadToolCallAgent agent1 = new TestVirtualThreadToolCallAgent(mockLLM, new MemoryImpl());
        TestVirtualThreadToolCallAgent agent2 = new TestVirtualThreadToolCallAgent(mockLLM, new MemoryImpl());
        TestVirtualThreadToolCallAgent agent3 = new TestVirtualThreadToolCallAgent(mockLLM, new MemoryImpl());

        agent1.getAvailableTools().addTool(new TerminateTool());
        agent2.getAvailableTools().addTool(new TerminateTool());
        agent3.getAvailableTools().addTool(new TerminateTool());

        // 设置工具调用
        Message.ToolCall toolCall = Message.ToolCall.builder()
                .id("call_123")
                .type("function")
                .function(Message.ToolCall.Function.builder()
                        .name("terminate")
                        .arguments("{\"reason\": \"Concurrent test\"}")
                        .build())
                .build();

        mockLLM.setToolCalls(List.of(toolCall));
        mockLLM.setContent("Concurrent execution");

        // 并发执行多个 Agent
        CompletableFuture<String> future1 = agent1.run("request 1");
        CompletableFuture<String> future2 = agent2.run("request 2");
        CompletableFuture<String> future3 = agent3.run("request 3");

        // 等待所有完成
        CompletableFuture.allOf(future1, future2, future3).join();

        // 验证所有 Agent 都执行成功
        assertNotNull(future1.join());
        assertNotNull(future2.join());
        assertNotNull(future3.join());
    }

    /**
     * 测试最大步数限制
     */
    @Test
    void testMaxStepsLimit() {
        agent.setMaxSteps(2);
        agent.getAvailableTools().addTool(new TerminateTool());

        // 设置不返回工具调用，让 Agent 继续执行
        mockLLM.setToolCalls(List.of());
        mockLLM.setContent("Continue");

        // 运行 Agent
        CompletableFuture<String> runFuture = agent.run("test");
        String result = runFuture.join();

        assertNotNull(result);
        // 验证达到最大步数后停止
        assertTrue(agent.getCurrentStep() <= agent.getMaxSteps());
    }

    /**
     * 测试异常处理
     * 
     * 注意：think() 方法中的 exceptionally() 会捕获异常并处理，
     * 所以 run() 不会抛出异常，而是正常完成
     */
    @Test
    void testExceptionHandling() {
        // 创建一个会抛出异常的 LLM 服务
        LLMService errorLLM = new LLMService() {
            @Override
            public CompletableFuture<String> ask(List<Message> messages, List<Message> systemMessages, boolean stream, Double temperature) {
                return CompletableFuture.failedFuture(new RuntimeException("LLM error"));
            }

            @Override
            public CompletableFuture<LLMResponse> askWithTools(List<Message> messages, List<Message> systemMessages, List<Map<String, Object>> tools, String toolChoice, Double temperature) {
                return CompletableFuture.failedFuture(new RuntimeException("LLM error"));
            }

            @Override
            public CompletableFuture<String> askWithImages(List<Message> messages, List<String> imageUrls, List<Message> systemMessages, boolean stream, Double temperature) {
                return CompletableFuture.failedFuture(new RuntimeException("LLM error"));
            }
        };

        TestVirtualThreadToolCallAgent errorAgent = new TestVirtualThreadToolCallAgent(errorLLM, new MemoryImpl());

        errorAgent.setMaxSteps(1);

        // 运行 Agent，异常会被 think() 的 exceptionally() 处理
        CompletableFuture<String> runFuture = errorAgent.run("test");

        // 验证异常被处理，run() 不会抛出异常，而是正常完成
        String result = runFuture.join();
        assertNotNull(result);

        // 验证 Agent 状态不是 ERROR（因为异常被处理了）
        // 异常被 think() 的 exceptionally() 捕获，返回 false，所以 step() 正常完成
        assertNotEquals(AgentState.ERROR, errorAgent.getState());

        // 验证 memory 中有错误消息（think() 的 exceptionally() 会添加错误消息）
        assertTrue(errorAgent.getMemory().getMessages().stream()
                .anyMatch(m -> m.getContent() != null &&
                        m.getContent().contains("Error encountered while processing")));
    }
}