package com.openmanus.domain.agent;

import com.openmanus.domain.memory.Memory;
import com.openmanus.domain.memory.MemoryImpl;
import com.openmanus.domain.memory.MemoryManager;
import com.openmanus.domain.memory.Message;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Agent 基类 - 对应 Python 版本的 app/agent/base.py BaseAgent
 *
 * 提供状态管理、记忆管理、运行循环的基础实现
 */
@Slf4j
@Getter
@Setter
public abstract class BaseAgent implements Agent {

    protected String name;
    protected String description;
    protected String systemPrompt;
    protected String nextStepPrompt;

    protected Memory memory;
    protected AgentState state;

    protected int maxSteps;
    protected int currentStep;
    protected int duplicateThreshold;

    public BaseAgent() {
        this(MemoryManager.createMemory());
    }

    protected BaseAgent(Memory memory) {
        this.memory = memory != null ? memory : new MemoryImpl();
        this.state = AgentState.IDLE;
        this.maxSteps = 10;
        this.currentStep = 0;
        this.duplicateThreshold = 2;
    }

    /**
     * 运行 Agent - 对应 Python: BaseAgent.run()
     *
     * 使用递归实现循环，更符合函数式风格
     */
    @Override
    public CompletableFuture<String> run(String request) {
        if (state != AgentState.IDLE) {
            return CompletableFuture.failedFuture(
                    new RuntimeException("Cannot run agent from state: " + state)
            );
        }

        // 添加用户请求到记忆
        if (request != null && !request.trim().isEmpty()) {
            updateMemory(Message.Role.USER, request, null);
        }

        // 切换到运行状态
        AgentState previousState = this.state;
        this.state = AgentState.RUNNING;

        List<String> results = new ArrayList<>();

        return executeLoop(results)
                .thenApply(summary -> {
                    this.state = previousState;
                    return summary;
                })
                .exceptionally(ex -> {
                    this.state = AgentState.ERROR;
                    log.error("Agent execution failed", ex);
                    return "Error: " + ex.getMessage();
                });
    }

    /**
     * 执行循环 - 对应 Python: BaseAgent.run() 中的 while 循环
     *
     * 使用递归实现，避免共享状态问题
     */
    private CompletableFuture<String> executeLoop(List<String> results) {
        if (currentStep >= maxSteps || state == AgentState.FINISHED) {
            if (currentStep >= maxSteps) {
                currentStep = 0;
                state = AgentState.IDLE;
                results.add("Terminated: Reached max steps (" + maxSteps + ")");
            }
            return CompletableFuture.completedFuture(String.join("\n", results));
        }

        currentStep++;
        log.info("Executing step {}/{}", currentStep, maxSteps);

        // 检查是否卡住)
        if (isStuck()) {
            handleStuckState();
        }

        // 执行单步
        return step()
                .thenCompose(stepResult -> {
                    results.add("Step " + currentStep + ": " + stepResult);
                    return executeLoop(results);  // 递归继续循环
                });
    }

    /**
     * 检查是否卡住 - 对应 Python: BaseAgent.is_stuck()
     *
     * 检测是否有重复的助手消息
     */
    protected boolean isStuck() {
        List<Message> messages = memory.getMessages();
        if (messages.size() < 2) {
            return false;
        }

        Message lastMessage = messages.get(messages.size() - 1);
        if (lastMessage.getContent() == null || lastMessage.getContent().isEmpty()) {
            return false;
        }

        // 检查是否有重复的助手消息
        int duplicateCount = 0;
        String lastContent = lastMessage.getContent();

        for (int i = messages.size() - 2; i >= 0; i--) {
            Message msg = messages.get(i);
            if (msg.getRole() == Message.Role.ASSISTANT &&
                lastContent.equals(msg.getContent())) {
                duplicateCount++;
            }
        }

        return duplicateCount >= duplicateThreshold;
    }

    /**
     * 处理卡住状态 - 对应 Python: BaseAgent.handle_stuck_state()
     */
    protected void handleStuckState() {
        String stuckPrompt = "Observed duplicate responses. " +
                "Consider new strategies and avoid repeating ineffective paths already attempted.";
        this.nextStepPrompt = stuckPrompt + "\n" + (this.nextStepPrompt != null ? this.nextStepPrompt : "");
        log.warn("Agent detected stuck state. Added prompt: {}", stuckPrompt);
    }

    /**
     * 更新记忆 - 对应 Python: BaseAgent.update_memory()
     */
    @Override
    public void updateMemory(Message.Role role, String content, String base64Image) {
        Message message;
        switch (role) {
            case USER:
                message = Message.userMessage(content, base64Image);
                break;
            case SYSTEM:
                message = Message.systemMessage(content);
                break;
            case ASSISTANT:
                message = Message.assistantMessage(content, base64Image);
                break;
            default:
                throw new IllegalArgumentException("Unsupported role: " + role);
        }
        memory.addMessage(message);
    }

    /**
     * 清理资源 - 对应 Python: BaseAgent.cleanup()
     */
    @Override
    public CompletableFuture<Void> cleanup() {
        // 默认实现，子类可以覆盖
        return CompletableFuture.completedFuture(null);
    }
}