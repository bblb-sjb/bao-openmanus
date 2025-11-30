package com.openmanus.domain.agent;

import com.openmanus.domain.memory.Message;
import com.openmanus.domain.memory.Memory;
import com.openmanus.infrastructure.memory.MemoryFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;

/**
 * BaseAgent 测试类
 */
@SpringBootTest
@TestPropertySource(properties = {
        "spring.data.redis.host=localhost",
        "spring.data.redis.port=6379",
        "openmanus.memory.redis-enabled=true"
})
class BaseAgentTest {

    @Autowired
    private MemoryFactory memoryFactory;

    /**
     * 测试用的 Agent 实现
     */
    static class TestAgent extends BaseAgent {
        private int stepCount = 0;
        private boolean shouldContinue = true;

        public TestAgent(Memory memory) {
            super(memory);
            this.name = "TestAgent";
            this.maxSteps = 5;
        }

        public void setShouldContinue(boolean shouldContinue) {
            this.shouldContinue = shouldContinue;
        }

        @Override
        public CompletableFuture<String> step() {
            stepCount++;
            if (stepCount >= 3) {
                shouldContinue = false;
                state = AgentState.FINISHED;
            }
            return CompletableFuture.completedFuture("Step " + stepCount);
        }
    }

    private TestAgent agent;

    @BeforeEach
    void setUp() {
        agent = createAgent();
    }

    private TestAgent createAgent() {
        String userId = "test-agent-" + UUID.randomUUID();
        Memory memory = memoryFactory.createMemoryForUser(userId);
        return new TestAgent(memory);
    }

    /**
     * 测试 Agent 运行循环 - 对应功能：BaseAgent.run()
     */
    @Test
    void testBaseAgentRun() {
        String request = "Test request";

        CompletableFuture<String> future = agent.run(request);
        String result = future.join();

        assertEquals(AgentState.IDLE, agent.getState());
        assertTrue(result.contains("Step"));
        boolean hasRequestInMemory = agent.getMemory().getMessages().stream()
                .anyMatch(msg -> msg.getRole() == Message.Role.USER &&
                        msg.getContent().equals(request));
        assertTrue(hasRequestInMemory, "Memory should contain the user request");
        assertEquals(3, agent.stepCount);  // 执行了 3 步后结束
    }

    /**
     * 测试最大步数限制
     */
    @Test
    void testAgentMaxSteps() {
        TestAgent limitedAgent = createAgent();
        limitedAgent.setMaxSteps(3);
        limitedAgent.setShouldContinue(true);

        CompletableFuture<String> future = limitedAgent.run("Test");
        String result = future.join();

        // 验证最多执行 3 步
        assertTrue(result.contains("Step 3"));
        assertTrue(result.contains("Terminated: Reached max steps"));
    }

    /**
     * 测试状态管理
     */
    @Test
    void testAgentStateManagement() {
        assertEquals(AgentState.IDLE, agent.getState());

        CompletableFuture<String> future = agent.run("Test");
        // 在运行过程中，状态应该是 RUNNING
        // 但由于是异步的，我们只能验证最终状态

        future.join();
        assertEquals(AgentState.IDLE, agent.getState());
    }

    /**
     * 测试从非 IDLE 状态运行
     */
    @Test
    void testRunFromNonIdleState() {
        agent.setState(AgentState.RUNNING);

        CompletableFuture<String> future = agent.run("Test");

        assertThrows(Exception.class, () -> {
            future.join();
        });
    }

    /**
     * 测试卡住检测
     */
    @Test
    void testStuckDetection() {
        // 添加重复的助手消息
        agent.updateMemory(Message.Role.ASSISTANT, "Same response", null);
        agent.updateMemory(Message.Role.ASSISTANT, "Same response", null);
        agent.updateMemory(Message.Role.ASSISTANT, "Same response", null);

        assertTrue(agent.isStuck());
    }

    /**
     * 测试记忆更新
     */
    @Test
    void testUpdateMemory() {
        agent.updateMemory(Message.Role.USER, "Hello", null);
        agent.updateMemory(Message.Role.ASSISTANT, "Hi there", null);

        assertEquals(2, agent.getMemory().getMessages().size());
        assertEquals(Message.Role.USER, agent.getMemory().getMessages().get(0).getRole());
        assertEquals(Message.Role.ASSISTANT, agent.getMemory().getMessages().get(1).getRole());
    }
}