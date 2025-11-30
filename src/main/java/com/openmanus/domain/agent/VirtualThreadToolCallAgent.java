package com.openmanus.domain.agent;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.openmanus.domain.memory.Memory;
import com.openmanus.domain.memory.Message;
import com.openmanus.domain.tool.Tool;
import com.openmanus.domain.tool.ToolCollection;
import com.openmanus.domain.tool.ToolResult;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * 虚拟线程版本的工具调用 Agent
 * 
 * 继承 VirtualThreadReActAgent，使用虚拟线程执行循环
 * 工具调用逻辑与 ToolCallAgent 完全相同，只是继承关系不同
 */
@Slf4j
@Getter
@Setter
public abstract class VirtualThreadToolCallAgent extends VirtualThreadReActAgent {

    protected ToolCollection availableTools;
    protected String toolChoice;  // "auto", "required", "none"
    protected List<String> specialToolNames;  // 特殊工具名称（如 terminate）
    protected List<Message.ToolCall> toolCalls;
    protected String currentBase64Image;
    protected Integer maxObserve;  // 最大观察长度

    protected ObjectMapper objectMapper;

    public VirtualThreadToolCallAgent() {
        super();
        this.availableTools = new ToolCollection();
        this.toolChoice = "auto";
        this.specialToolNames = new ArrayList<>();
        this.toolCalls = new ArrayList<>();
        this.objectMapper = new ObjectMapper();
        this.maxObserve = null;
    }

    protected VirtualThreadToolCallAgent(Memory memory) {
        super(memory);
        this.availableTools = new ToolCollection();
        this.toolChoice = "auto";
        this.specialToolNames = new ArrayList<>();
        this.toolCalls = new ArrayList<>();
        this.objectMapper = new ObjectMapper();
        this.maxObserve = null;
    }

    /**
     * 思考：调用 LLM 决定使用哪些工具
     * 实现与 ToolCallAgent.think() 完全相同
     */
    @Override
    public CompletableFuture<Boolean> think() {
        if (nextStepPrompt != null && !nextStepPrompt.trim().isEmpty()) {
            Message userMsg = Message.userMessage(nextStepPrompt);
            memory.addMessage(userMsg);
        }

        List<Message> systemMessages = new ArrayList<>();
        if (systemPrompt != null && !systemPrompt.trim().isEmpty()) {
            systemMessages.add(Message.systemMessage(systemPrompt));
        }

        return getLLMService().askWithTools(
                        memory.getMessages(),
                        systemMessages,
                        availableTools.toFunctionCallFormats(),
                        toolChoice,
                        null
                )
                .thenApply(response -> {
                    if (response == null) {
                        log.error("No response received from LLM");
                        memory.addMessage(Message.assistantMessage(
                                "Error: No response received from LLM"
                        ));
                        return false;
                    }

                    this.toolCalls = response.getToolCalls() != null ?
                            response.getToolCalls() : new ArrayList<>();
                    String content = response.getContent() != null ?
                            response.getContent() : "";

                    log.info("✨ {}'s thoughts: {}", name, content);
                    log.info("🛠️ {} selected {} tools to use", name, toolCalls.size());

                    if (!toolCalls.isEmpty()) {
                        List<String> toolNames = toolCalls.stream()
                                .map(tc -> tc.getFunction().getName())
                                .toList();
                        log.info("🧰 Tools being prepared: {}", toolNames);
                    }

                    if ("none".equals(toolChoice)) {
                        if (!toolCalls.isEmpty()) {
                            log.warn("🤔 Hmm, {} tried to use tools when they weren't available!", name);
                        }
                        if (!content.isEmpty()) {
                            memory.addMessage(Message.assistantMessage(content));
                            return true;
                        }
                        return false;
                    }

                    Message assistantMsg = !toolCalls.isEmpty() ?
                            Message.fromToolCalls(content, toolCalls) :
                            Message.assistantMessage(content);
                    memory.addMessage(assistantMsg);

                    if ("required".equals(toolChoice) && toolCalls.isEmpty()) {
                        return true;
                    }

                    if ("auto".equals(toolChoice) && toolCalls.isEmpty()) {
                        return !content.isEmpty();
                    }

                    return !toolCalls.isEmpty();
                })
                .exceptionally(ex -> {
                    log.error("🚨 Oops! The {}'s thinking process hit a snag", name, ex);
                    memory.addMessage(Message.assistantMessage(
                            "Error encountered while processing: " + ex.getMessage()
                    ));
                    return false;
                });
    }

    /**
     * 行动：执行工具调用
     * 实现与 ToolCallAgent.act() 完全相同
     */
    @Override
    public CompletableFuture<String> act() {
        if (toolCalls == null || toolCalls.isEmpty()) {
            if ("required".equals(toolChoice)) {
                return CompletableFuture.failedFuture(
                        new RuntimeException("Tool calls required but none provided")
                );
            }

            List<Message> messages = memory.getMessages();
            if (!messages.isEmpty()) {
                Message lastMsg = messages.get(messages.size() - 1);
                return CompletableFuture.completedFuture(
                        lastMsg.getContent() != null ?
                                lastMsg.getContent() : "No content or commands to execute"
                );
            }
            return CompletableFuture.completedFuture("No content or commands to execute");
        }

        // 执行所有工具调用（并发执行）
        List<CompletableFuture<String>> futures = new ArrayList<>();

        for (Message.ToolCall command : toolCalls) {
            currentBase64Image = null;

            CompletableFuture<String> future = executeTool(command)
                    .thenApply(result -> {
                        String observation = result;
                        if (maxObserve != null && observation.length() > maxObserve) {
                            observation = observation.substring(0, maxObserve);
                        }

                        log.info("🎯 Tool '{}' completed its mission! Result: {}",
                                command.getFunction().getName(), observation);

                        Message toolMsg = Message.toolMessage(
                                observation,
                                command.getFunction().getName(),
                                command.getId(),
                                currentBase64Image
                        );
                        memory.addMessage(toolMsg);

                        return observation;
                    });

            futures.add(future);
        }

        return CompletableFuture.allOf(futures.toArray(new CompletableFuture[0]))
                .thenApply(v -> {
                    List<String> results = new ArrayList<>();
                    for (CompletableFuture<String> future : futures) {
                        try {
                            results.add(future.join());
                        } catch (Exception e) {
                            results.add("Error: " + e.getMessage());
                        }
                    }
                    return String.join("\n\n", results);
                });
    }

    /**
     * 执行单个工具
     * 实现与 ToolCallAgent.executeTool() 完全相同
     */
    protected CompletableFuture<String> executeTool(Message.ToolCall command) {
        if (command == null || command.getFunction() == null ||
            command.getFunction().getName() == null) {
            return CompletableFuture.completedFuture("Error: Invalid command format");
        }

        String toolName = command.getFunction().getName();
        if (!availableTools.hasTool(toolName)) {
            return CompletableFuture.completedFuture("Error: Unknown tool '" + toolName + "'");
        }

        try {
            String argumentsJson = command.getFunction().getArguments();
            Map<String, Object> args = objectMapper.readValue(
                    argumentsJson != null ? argumentsJson : "{}",
                    new TypeReference<Map<String, Object>>() {}
            );

            log.info("🔧 Activating tool: '{}'...", toolName);

            return availableTools.execute(toolName, args)
                    .thenCompose(result -> {
                        handleSpecialTool(toolName, result);

                        if (result.getBase64Image() != null) {
                            currentBase64Image = result.getBase64Image();
                        }

                        String observation = result.isValid() ?
                                String.format("Observed output of cmd `%s` executed:\n%s",
                                        toolName, result) :
                                String.format("Cmd `%s` completed with no output", toolName);

                        return CompletableFuture.completedFuture(observation);
                    });

        } catch (Exception e) {
            log.error("Error executing tool '{}'", toolName, e);
            return CompletableFuture.completedFuture(
                    "Error: Tool '" + toolName + "' encountered a problem: " + e.getMessage()
            );
        }
    }

    /**
     * 处理特殊工具
     */
    protected void handleSpecialTool(String toolName, ToolResult result) {
        if (!isSpecialTool(toolName)) {
            return;
        }

        if (shouldFinishExecution(toolName, result)) {
            log.info("🏁 Special tool '{}' has completed the task!", toolName);
            this.state = AgentState.FINISHED;
        }
    }

    /**
     * 判断是否应该结束执行
     */
    protected boolean shouldFinishExecution(String toolName, ToolResult result) {
        return true;
    }

    /**
     * 检查是否是特殊工具
     */
    protected boolean isSpecialTool(String name) {
        return specialToolNames.stream()
                .anyMatch(special -> special.equalsIgnoreCase(name));
    }

    /**
     * 获取 LLM 服务（子类需要实现）
     */
    protected abstract com.openmanus.domain.llm.LLMService getLLMService();

    /**
     * 清理资源
     */
    @Override
    public CompletableFuture<Void> cleanup() {
        log.info("🧹 Cleaning up resources for agent '{}'...", name);

        List<CompletableFuture<Void>> cleanupFutures = new ArrayList<>();
        for (Tool tool : availableTools.getToolMap().values()) {
            cleanupFutures.add(tool.cleanup());
        }

        return CompletableFuture.allOf(cleanupFutures.toArray(new CompletableFuture[0]))
                .thenRun(() -> log.info("✨ Cleanup complete for agent '{}'.", name));
    }
}