package com.openmanus.domain.agent;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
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
 * 工具调用 Agent - 对应 Python 版本的 app/agent/toolcall.py ToolCallAgent
 *
 * 扩展 ReActAgent，实现工具调用功能：
 * - think(): 调用 LLM 决定使用哪些工具
 * - act(): 执行工具调用
 * 
 * 继承关系：ToolCallAgent → ReActAgent → BaseAgent
 * 使用递归方案（executeLoop）实现循环
 *
 */
@Slf4j
@Getter
@Setter
public abstract class ToolCallAgent extends ReActAgent {

    protected ToolCollection availableTools;
    protected String toolChoice;  // "auto", "required", "none"
    protected List<String> specialToolNames;
    protected List<Message.ToolCall> toolCalls;
    protected String currentBase64Image;
    protected Integer maxObserve;  // 最大观察长度

    protected ObjectMapper objectMapper;

    public ToolCallAgent() {
        super();
        this.availableTools = new ToolCollection();
        this.toolChoice = "auto";
        this.specialToolNames = new ArrayList<>();
        this.toolCalls = new ArrayList<>();
        this.objectMapper = new ObjectMapper();
        this.maxObserve = null;
    }

    /**
     * 思考：调用 LLM 决定使用哪些工具 - 对应 Python: ToolCallAgent.think()
     */
    @Override
    public CompletableFuture<Boolean> think() {
        // 如果有 next_step_prompt，添加到消息中
        if (nextStepPrompt != null && !nextStepPrompt.trim().isEmpty()) {
            Message userMsg = Message.userMessage(nextStepPrompt);
            memory.addMessage(userMsg);
        }

        // 准备系统消息
        List<Message> systemMessages = new ArrayList<>();
        if (systemPrompt != null && !systemPrompt.trim().isEmpty()) {
            systemMessages.add(Message.systemMessage(systemPrompt));
        }

        // 检查任务是否可能已完成（基于工具执行结果）
        String completionHint = checkTaskCompletion();
        String actualToolChoice = toolChoice;
        if (completionHint != null && !completionHint.isEmpty()) {
            // 如果检测到任务可能已完成，尝试直接提取答案并终止
            String extractedAnswer = extractAnswerFromToolResults();
            if (extractedAnswer != null && !extractedAnswer.isEmpty()) {
                log.info("✅ Task completed. Extracted answer: {}", extractedAnswer);
                memory.addMessage(Message.assistantMessage(extractedAnswer));
                this.state = AgentState.FINISHED; // 直接设置状态为完成，终止执行
                return CompletableFuture.completedFuture(true);
            }
            // 如果无法提取答案，强制 LLM 返回答案而不是工具调用
            systemMessages.add(Message.systemMessage(
                    "IMPORTANT: " + completionHint + 
                    " You MUST return the final answer directly in your response content without calling any tools. " +
                    "Do NOT call any tools. Just provide the answer to the user's question."
            ));
            // 强制设置为 "none"，禁止工具调用
            actualToolChoice = "none";
            log.info("🔍 Task completion detected, forcing LLM to return final answer (tool_choice=none)");
        }

        // 调用 LLM 进行工具调用
        return getLLMService().askWithTools(
                        memory.getMessages(),
                        systemMessages,
                        availableTools.toFunctionCallFormats(),
                        actualToolChoice,  // 使用实际工具选择策略
                        null  // temperature
                )
                .thenApply(response -> {
                    // 处理响应
                    if (response == null) {
                        log.error("No response received from LLM");
                        memory.addMessage(Message.assistantMessage(
                                "Error: No response received from LLM"
                        ));
                        return false;
                    }

                    // 提取工具调用和内容
                    this.toolCalls = response.getToolCalls() != null ?
                            response.getToolCalls() : new ArrayList<>();
                    String content = response.getContent() != null ?
                            response.getContent() : "";

                    log.info("✨ {}'s thoughts: {}", name, content.isEmpty() ? "(empty)" : content);
                    log.info("🛠️ {} selected {} tools to use", name, toolCalls.size());

                    // 检测重复的工具调用（仅对非多步骤任务生效）
                    String userQuestion = "";
                    for (Message msg : memory.getMessages()) {
                        if (msg.getRole() == Message.Role.USER && msg.getContent() != null) {
                            userQuestion = msg.getContent().toLowerCase();
                            break;
                        }
                    }
                    
                    // 检测是否为多步骤任务
                    boolean isMultiStepTask = userQuestion.contains("然后") || 
                                              userQuestion.contains("接着") || 
                                              userQuestion.contains("再") ||
                                              userQuestion.contains("并") ||
                                              userQuestion.contains("and then") ||
                                              userQuestion.contains("then");
                    boolean hasSearchTask = userQuestion.contains("搜索") || 
                                           userQuestion.contains("search") ||
                                           userQuestion.contains("查找") ||
                                           userQuestion.contains("find");
                    
                    // 对于多步骤任务或搜索任务，不因为重复工具调用就终止
                    // 只有当任务真的完成时才终止
                    if (!toolCalls.isEmpty() && detectRepeatedToolCalls(toolCalls)) {
                        // 如果是多步骤任务或搜索任务，先检查任务是否真的完成
                        if (isMultiStepTask || hasSearchTask) {
                            // 检查任务是否真的完成
                            String taskCompletionStatus = checkTaskCompletion();
                            if (taskCompletionStatus == null) {
                                // 任务未完成，允许继续执行（但记录警告）
                                log.warn("⚠️ Detected repeated tool calls in multi-step task, but task is not complete yet. Allowing execution to continue.");
                            } else {
                                // 任务已完成，可以终止
                                log.warn("⚠️ Detected repeated tool calls, but task is complete. Forcing LLM to return answer.");
                                this.toolCalls = new ArrayList<>();
                                String extractedAnswer = extractAnswerFromToolResults();
                                if (extractedAnswer != null && !extractedAnswer.isEmpty()) {
                                    content = extractedAnswer;
                                } else if (content.isEmpty()) {
                                    content = "I have already completed the requested task. " +
                                             "Based on the tool execution results, the answer is available. " +
                                             "I should provide the final answer to the user.";
                                }
                                this.state = AgentState.FINISHED;
                            }
                        } else {
                            // 对于简单任务，重复工具调用可能意味着卡住了
                            log.warn("⚠️ Detected repeated tool calls. Forcing LLM to return answer instead.");
                            this.toolCalls = new ArrayList<>();
                            String extractedAnswer = extractAnswerFromToolResults();
                            if (extractedAnswer != null && !extractedAnswer.isEmpty()) {
                                content = extractedAnswer;
                            } else if (content.isEmpty()) {
                                content = "I have already executed the requested tool. " +
                                         "Based on the tool execution results, the answer is available. " +
                                         "I should provide the final answer to the user.";
                            }
                            this.state = AgentState.FINISHED;
                        }
                    }

                    if (!toolCalls.isEmpty()) {
                        List<String> toolNames = toolCalls.stream()
                                .map(tc -> tc.getFunction().getName())
                                .toList();
                        log.info("🧰 Tools being prepared: {}", toolNames);
                        if (!toolCalls.isEmpty()) {
                            log.info("🔧 Tool arguments: {}",
                                    toolCalls.get(0).getFunction().getArguments());
                        }
                    }

                    // 处理不同的 tool_choice 模式
                    // 注意：这里使用 actualToolChoice（可能是强制设置的 "none"）
                    String effectiveToolChoice = completionHint != null ? "none" : toolChoice;
                    
                    if ("none".equals(effectiveToolChoice)) {
                        if (!toolCalls.isEmpty()) {
                            log.warn("🤔 Hmm, {} tried to use tools when tool_choice=none! Ignoring tool calls.", name);
                            // 强制移除工具调用
                            this.toolCalls = new ArrayList<>();
                        }
                        if (!content.isEmpty()) {
                            memory.addMessage(Message.assistantMessage(content));
                            // 如果检测到任务完成，设置状态为完成
                            if (completionHint != null) {
                                this.state = AgentState.FINISHED;
                            }
                            return true;
                        }
                        // 如果内容为空，尝试从工具执行结果中提取答案
                        if (completionHint != null) {
                            String extractedAnswer = extractAnswerFromToolResults();
                            if (extractedAnswer != null && !extractedAnswer.isEmpty()) {
                                memory.addMessage(Message.assistantMessage(extractedAnswer));
                                this.state = AgentState.FINISHED; // 设置状态为完成
                                return true;
                            }
                        }
                        return false;
                    }

                    // 创建助手消息
                    Message assistantMsg = !toolCalls.isEmpty() ?
                            Message.fromToolCalls(content, toolCalls) :
                            Message.assistantMessage(content);
                    memory.addMessage(assistantMsg);

                    if ("required".equals(effectiveToolChoice) && toolCalls.isEmpty()) {
                        return true;  // 将在 act() 中处理
                    }

                    // 当 tool_choice 为 "auto" 时：
                    // - 如果没有工具调用但有内容，说明任务完成，返回 true 让 Agent 输出答案
                    // - 如果有工具调用，需要执行工具
                    if ("auto".equals(effectiveToolChoice)) {
                        if (toolCalls.isEmpty()) {
                            // 没有工具调用，如果有内容说明任务完成
                            if (!content.isEmpty()) {
                                return true;
                            }
                            // 如果内容为空但检测到任务完成，尝试提取答案
                            if (completionHint != null) {
                                String extractedAnswer = extractAnswerFromToolResults();
                                if (extractedAnswer != null && !extractedAnswer.isEmpty()) {
                                    memory.addMessage(Message.assistantMessage(extractedAnswer));
                                    this.state = AgentState.FINISHED; // 设置状态为完成
                                    return true;
                                }
                            }
                            return false;
                        } else {
                            // 有工具调用，需要执行
                            return true;
                        }
                    }

                    // 其他情况：有工具调用就执行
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
     * 行动：执行工具调用 - 对应 Python: ToolCallAgent.act()
     */
    @Override
    public CompletableFuture<String> act() {
        if (toolCalls == null || toolCalls.isEmpty()) {
            if ("required".equals(toolChoice)) {
                return CompletableFuture.failedFuture(
                        new RuntimeException("Tool calls required but none provided")
                );
            }

            // 返回最后一条消息的内容
            List<Message> messages = memory.getMessages();
            if (!messages.isEmpty()) {
                Message lastMsg = messages.get(messages.size() - 1);
                String answer = lastMsg.getContent() != null ?
                        lastMsg.getContent() : "No content or commands to execute";
                
                // 如果最后一条消息是助手消息且有内容，说明任务已完成
                if (lastMsg.getRole() == Message.Role.ASSISTANT && 
                    answer != null && !answer.isEmpty() && 
                    !answer.equals("No content or commands to execute")) {
                    // 检查是否已经有答案（不是空内容或错误消息）
                    if (!answer.startsWith("Error:") && !answer.startsWith("No content")) {
                        log.info("✅ Task completed. Final answer: {}", answer);
                        this.state = AgentState.FINISHED; // 设置状态为完成
                    }
                }
                
                return CompletableFuture.completedFuture(answer);
            }
            return CompletableFuture.completedFuture("No content or commands to execute");
        }

        // 执行所有工具调用（并发执行）
        List<CompletableFuture<String>> futures = new ArrayList<>();

        for (Message.ToolCall command : toolCalls) {
            currentBase64Image = null;  // 重置

            CompletableFuture<String> future = executeTool(command)
                    .thenApply(result -> {
                        // 限制观察长度
                        String observation = result;
                        if (maxObserve != null && observation.length() > maxObserve) {
                            observation = observation.substring(0, maxObserve);
                        }

                        log.info("🎯 Tool '{}' completed its mission! Result: {}",
                                command.getFunction().getName(), observation);

                        // 添加工具响应到记忆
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

        // 等待所有工具执行完成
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
     * 执行单个工具 - 对应 Python: ToolCallAgent.execute_tool()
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
            // 解析参数
            String argumentsJson = command.getFunction().getArguments();
            Map<String, Object> args = objectMapper.readValue(
                    argumentsJson != null ? argumentsJson : "{}",
                    new TypeReference<Map<String, Object>>() {}
            );

            log.info("🔧 Activating tool: '{}'...", toolName);

            // 执行工具
            return availableTools.execute(toolName, args)
                    .thenCompose(result -> {
                        // 处理特殊工具
                        handleSpecialTool(toolName, result);

                        // 检查是否有 base64_image
                        if (result.getBase64Image() != null) {
                            currentBase64Image = result.getBase64Image();
                        }

                        // 格式化结果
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
     * 处理特殊工具 - 对应 Python: ToolCallAgent._handle_special_tool()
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
     * 判断是否应该结束执行 - 对应 Python: ToolCallAgent._should_finish_execution()
     */
    protected boolean shouldFinishExecution(String toolName, ToolResult result) {
        return true;  // 默认特殊工具执行后结束
    }

    /**
     * 检查是否是特殊工具 - 对应 Python: ToolCallAgent._is_special_tool()
     */
    protected boolean isSpecialTool(String name) {
        return specialToolNames.stream()
                .anyMatch(special -> special.equalsIgnoreCase(name));
    }

    /**
     * 检查任务是否可能已完成
     * 通过分析工具执行结果和用户问题，判断是否已经获取到答案
     * 
     * @return 如果检测到任务可能已完成，返回提示信息；否则返回 null
     */
    protected String checkTaskCompletion() {
        List<Message> messages = memory.getMessages();
        if (messages.size() < 3) {
            return null;  // 消息太少，无法判断
        }

        // 获取用户的问题
        String userQuestion = "";
        for (Message msg : messages) {
            if (msg.getRole() == Message.Role.USER && msg.getContent() != null) {
                userQuestion = msg.getContent().toLowerCase();
                break;
            }
        }

        if (userQuestion.isEmpty()) {
            return null;
        }

        // 检测多步骤任务（包含"然后"、"接着"、"再"、"并"等连接词）
        boolean isMultiStepTask = userQuestion.contains("然后") || 
                                  userQuestion.contains("接着") || 
                                  userQuestion.contains("再") ||
                                  userQuestion.contains("并") ||
                                  userQuestion.contains("and then") ||
                                  userQuestion.contains("then");
        
        // 检测搜索任务
        boolean hasSearchTask = userQuestion.contains("搜索") || 
                               userQuestion.contains("search") ||
                               userQuestion.contains("查找") ||
                               userQuestion.contains("find");
        
        // 检测提取多个结果的任务（如"前三个"、"前5个"等）
        boolean hasMultipleExtraction = userQuestion.matches(".*前[\\d一二三四五六七八九十]+个.*") ||
                                       userQuestion.matches(".*first\\s+\\d+.*") ||
                                       userQuestion.matches(".*top\\s+\\d+.*");

        // 如果有多步骤任务，需要更仔细地检查
        if (isMultiStepTask || hasSearchTask) {
            // 检查是否执行了搜索操作
            boolean hasSearched = false;
            boolean hasInputSearchText = false;  // 检查是否输入了搜索关键词
            boolean hasExtractedResults = false;
            
            // 检查所有工具执行结果和工具调用
            for (int i = messages.size() - 1; i >= 0; i--) {
                Message msg = messages.get(i);
                
                // 检查工具调用，看是否输入了搜索文本
                if (msg.getRole() == Message.Role.ASSISTANT && msg.getToolCalls() != null) {
                    for (Message.ToolCall toolCall : msg.getToolCalls()) {
                        if (toolCall.getFunction() != null && 
                            "browser_use".equals(toolCall.getFunction().getName())) {
                            String args = toolCall.getFunction().getArguments();
                            if (args != null && args.contains("input_text")) {
                                // 检查是否输入了搜索关键词（包含用户问题中的关键词）
                                if (userQuestion.contains("java") && args.toLowerCase().contains("java")) {
                                    hasInputSearchText = true;
                                } else if (userQuestion.contains("虚拟线程") && args.contains("虚拟线程")) {
                                    hasInputSearchText = true;
                                } else if (userQuestion.contains("搜索") && args.contains("text")) {
                                    hasInputSearchText = true;
                                }
                            }
                        }
                    }
                }
                
                // 检查工具执行结果
                if (msg.getRole() == Message.Role.TOOL && msg.getContent() != null) {
                    String toolResult = msg.getContent().toLowerCase();
                    
                    // 检查是否执行了搜索（通过检查 URL 是否包含搜索关键词或搜索参数）
                    if (toolResult.contains("wd=") || 
                        toolResult.contains("q=") ||
                        toolResult.contains("query=") ||
                        toolResult.contains("search") ||
                        toolResult.contains("baidu.com/s") ||  // 百度搜索结果页面
                        toolResult.contains("google.com/search")) {  // Google 搜索结果页面
                        hasSearched = true;
                    }
                    
                    // 检查是否输入了搜索文本（通过检查工具结果）
                    if (toolResult.contains("input text") || toolResult.contains("输入")) {
                        // 检查是否包含搜索关键词
                        if (userQuestion.contains("java") && toolResult.contains("java")) {
                            hasInputSearchText = true;
                        } else if (userQuestion.contains("虚拟线程") && toolResult.contains("虚拟线程")) {
                            hasInputSearchText = true;
                        }
                    }
                    
                    // 检查是否提取了多个结果
                    if (hasMultipleExtraction) {
                        // 检查是否包含多个标题或结果
                        // 新的提取格式：Search Results:\n1. 标题1\n2. 标题2\n...
                        if (toolResult.contains("Search Results:") || toolResult.contains("search results:")) {
                            // 计算编号列表的数量（1. 2. 3. 等）
                            int titleCount = countNumberedTitles(toolResult);
                            if (titleCount >= 3) {  // 至少提取了3个标题
                                hasExtractedResults = true;
                                log.info("✅ Found {} search result titles in extracted content", titleCount);
                            }
                        } else {
                            // 使用旧的统计方法
                            int titleCount = countTitlesInResult(toolResult);
                            if (titleCount >= 3) {  // 至少提取了3个标题
                                hasExtractedResults = true;
                            }
                        }
                    } else if (toolResult.contains("extracted content:") && 
                              toolResult.length() > 100) {  // 有实际内容
                        hasExtractedResults = true;
                    }
                }
            }
            
            // 对于直接构造搜索 URL 的情况，hasSearched = true 就等同于 hasInputSearchText = true
            // 因为直接构造 URL 本身就是一种"输入搜索文本"的方式
            if (hasSearched && !hasInputSearchText) {
                // 检查是否是通过 URL 直接搜索（URL 中包含搜索参数）
                boolean isDirectUrlSearch = false;
                for (int i = messages.size() - 1; i >= 0 && i >= messages.size() - 5; i--) {
                    Message msg = messages.get(i);
                    if (msg.getRole() == Message.Role.ASSISTANT && msg.getToolCalls() != null) {
                        for (Message.ToolCall toolCall : msg.getToolCalls()) {
                            if (toolCall.getFunction() != null && 
                                "browser_use".equals(toolCall.getFunction().getName())) {
                                String args = toolCall.getFunction().getArguments();
                                if (args != null && (args.contains("wd=") || args.contains("q=") || 
                                    args.contains("query=") || args.contains("/s?") || 
                                    args.contains("/search?"))) {
                                    isDirectUrlSearch = true;
                                    break;
                                }
                            }
                        }
                    }
                    if (isDirectUrlSearch) break;
                }
                if (isDirectUrlSearch) {
                    hasInputSearchText = true;  // 直接构造 URL 等同于输入搜索文本
                    log.debug("Direct URL search detected, treating as search text input");
                }
            }
            
            // 对于搜索任务，必须完成搜索（输入搜索文本 + 执行搜索）
            if (hasSearchTask) {
                if (!hasInputSearchText && !hasSearched) {
                    log.debug("Search task not complete: search text not input and search not executed yet");
                    return null;  // 既没输入搜索关键词，也没执行搜索，任务未完成
                }
                // 如果已经执行了搜索（hasSearched），即使没有显式输入文本（直接构造 URL），也认为搜索已完成
                if (!hasSearched) {
                    log.debug("Search task not complete: search not executed yet");
                    return null;  // 还没执行搜索，任务未完成
                }
            }
            
            // 对于需要提取多个结果的任务，必须提取到足够的结果
            if (hasMultipleExtraction && !hasExtractedResults) {
                log.debug("Multi-extraction task not complete: not enough results extracted");
                return null;  // 还没提取到足够的结果，任务未完成
            }
            
            // 如果搜索和提取都完成了，才认为任务完成
            if (hasSearchTask) {
                // 对于搜索任务：必须执行了搜索（hasSearched）且提取了结果（hasExtractedResults）
                // hasInputSearchText 不是必须的（因为可以直接构造 URL）
                if (hasSearched && hasExtractedResults) {
                    log.info("✅ Search task completed: searched={}, extractedResults={}", 
                            hasSearched, hasExtractedResults);
                    return "The search task has been completed and results have been extracted. " +
                           "The user's question has been answered.";
                }
            } else if (hasExtractedResults) {
                return "The extraction task has been completed. " +
                       "The user's question has been answered.";
            }
        }

        // 检查最近的工具执行结果（最后 3 条消息）
        int checkCount = Math.min(3, messages.size());
        for (int i = messages.size() - 1; i >= messages.size() - checkCount && i >= 0; i--) {
            Message msg = messages.get(i);
            if (msg.getRole() == Message.Role.TOOL && msg.getContent() != null) {
                String toolResult = msg.getContent().toLowerCase();
                
                // 检查是否包含常见的问题答案模式
                boolean hasAnswer = false;
                String answerHint = null;

                // 检查页面标题相关的问题（仅当不是多步骤任务时）
                if (!isMultiStepTask && (userQuestion.contains("标题") || userQuestion.contains("title"))) {
                    if (toolResult.contains("page title:") || toolResult.contains("title:")) {
                        // 对于简单的"告诉我页面标题"任务，可以直接返回
                        if (!userQuestion.contains("搜索") && !userQuestion.contains("search") &&
                            !userQuestion.contains("提取") && !userQuestion.contains("extract")) {
                            hasAnswer = true;
                            String title = extractTitle(toolResult);
                            if (title != null) {
                                answerHint = "The tool execution has returned the page title: " + title + 
                                           ". The user's question has been answered.";
                            }
                        }
                    }
                }

                // 检查内容提取相关的问题（仅当不是多步骤任务时）
                if (!isMultiStepTask && (userQuestion.contains("内容") || userQuestion.contains("content") || 
                    userQuestion.contains("提取") || userQuestion.contains("extract"))) {
                    if (toolResult.contains("extracted content:") || toolResult.contains("content:")) {
                        hasAnswer = true;
                        answerHint = "The tool execution has extracted the requested content. " +
                                   "The user's question has been answered.";
                    }
                }

                // 检查导航相关的问题（仅当没有其他任务时）
                if (!isMultiStepTask && !hasSearchTask && 
                    (userQuestion.contains("访问") || userQuestion.contains("visit") || 
                     userQuestion.contains("打开") || userQuestion.contains("open"))) {
                    if (toolResult.contains("navigated to") || toolResult.contains("page title:")) {
                        // 如果用户只是要求访问，导航完成即可
                        if (!userQuestion.contains("标题") && !userQuestion.contains("title") &&
                            !userQuestion.contains("内容") && !userQuestion.contains("content")) {
                            hasAnswer = true;
                            answerHint = "The tool execution has successfully navigated to the requested URL. " +
                                       "The navigation task is complete.";
                        }
                    }
                }

                if (hasAnswer && answerHint != null) {
                    log.info("✅ Task completion detected: {}", answerHint);
                    return answerHint;
                }
            }
        }

        return null;
    }
    
    /**
     * 统计工具结果中的标题数量
     * 特别针对搜索结果页面，尝试识别搜索结果标题
     */
    private int countTitlesInResult(String toolResult) {
        // 尝试匹配多个标题模式
        int count = 0;
        
        // 模式1: 搜索结果标题（百度、Google等搜索引擎的结果标题）
        // 通常格式为：<h3><a>标题</a></h3> 或类似的格式
        String[] searchResultPatterns = {
            "<h3[^>]*>.*?<a[^>]*>.*?</a>.*?</h3>",  // 百度搜索结果标题
            "<h3[^>]*>.*?</h3>",  // 通用 h3 标题
            "class=\"[^\"]*title[^\"]*\".*?>(.*?)</",  // 包含 title class 的元素
            "data-title=\"([^\"]+)\"",  // data-title 属性
        };
        
        for (String pattern : searchResultPatterns) {
            java.util.regex.Pattern p = java.util.regex.Pattern.compile(pattern, 
                    java.util.regex.Pattern.CASE_INSENSITIVE | java.util.regex.Pattern.DOTALL);
            java.util.regex.Matcher m = p.matcher(toolResult);
            while (m.find()) {
                count++;
            }
        }
        
        // 模式2: 通用标题模式
        String[] generalPatterns = {
            "title:\\s*[^\\n]+",
            "标题[：:]\\s*[^\\n]+",
            "<h[1-6][^>]*>.*?</h[1-6]>",  // HTML 标题标签
            "第\\s*[\\d一二三四五六七八九十]+\\s*个.*?标题"
        };
        
        for (String pattern : generalPatterns) {
            java.util.regex.Pattern p = java.util.regex.Pattern.compile(pattern, 
                    java.util.regex.Pattern.CASE_INSENSITIVE | java.util.regex.Pattern.DOTALL);
            java.util.regex.Matcher m = p.matcher(toolResult);
            while (m.find()) {
                count++;
            }
        }
        
        // 如果提取的内容看起来像搜索结果页面（包含大量链接和标题），尝试更精确的匹配
        if (toolResult.contains("extracted content:") && 
            (toolResult.contains("百度") || toolResult.contains("baidu") || 
             toolResult.contains("search") || toolResult.contains("搜索结果"))) {
            // 尝试匹配搜索结果中的链接文本（通常是标题）
            java.util.regex.Pattern linkPattern = java.util.regex.Pattern.compile(
                "<a[^>]*href[^>]*>([^<]+)</a>", 
                java.util.regex.Pattern.CASE_INSENSITIVE
            );
            java.util.regex.Matcher linkMatcher = linkPattern.matcher(toolResult);
            int linkCount = 0;
            while (linkMatcher.find() && linkCount < 10) {  // 最多统计10个链接
                String linkText = linkMatcher.group(1).trim();
                // 过滤掉太短的链接文本（可能是导航链接）
                if (linkText.length() > 5 && !linkText.matches(".*[\\u4e00-\\u9fa5].*")) {
                    // 如果包含中文，更可能是搜索结果标题
                    count++;
                }
                linkCount++;
            }
        }
        
        return count;
    }
    
    /**
     * 统计编号列表中的标题数量（用于新的搜索结果提取格式）
     * 格式：Search Results:\n1. 标题1\n2. 标题2\n...
     */
    private int countNumberedTitles(String toolResult) {
        int count = 0;
        // 匹配 "1. 标题"、"2. 标题" 等格式
        java.util.regex.Pattern pattern = java.util.regex.Pattern.compile(
            "^\\s*\\d+\\.\\s+.+$", 
            java.util.regex.Pattern.MULTILINE
        );
        java.util.regex.Matcher matcher = pattern.matcher(toolResult);
        while (matcher.find()) {
            count++;
        }
        return count;
    }

    /**
     * 从工具执行结果中提取页面标题
     */
    private String extractTitle(String toolResult) {
        // 尝试提取 "Page title: Example Domain" 中的标题
        String[] patterns = {
            "page title:\\s*([^\\n]+)",
            "title:\\s*([^\\n]+)",
            "标题[：:]\\s*([^\\n]+)"
        };
        
        for (String pattern : patterns) {
            java.util.regex.Pattern p = java.util.regex.Pattern.compile(pattern, 
                    java.util.regex.Pattern.CASE_INSENSITIVE);
            java.util.regex.Matcher m = p.matcher(toolResult);
            if (m.find()) {
                String title = m.group(1).trim();
                // 移除可能的引号或多余空格
                title = title.replaceAll("^[\"']|[\"']$", "").trim();
                if (!title.isEmpty()) {
                    return title;
                }
            }
        }
        
        return null;
    }

    /**
     * 检测重复的工具调用
     * 检查当前工具调用是否与最近的工具调用重复
     * 
     * @param currentToolCalls 当前的工具调用列表
     * @return 如果检测到重复，返回 true
     */
    protected boolean detectRepeatedToolCalls(List<Message.ToolCall> currentToolCalls) {
        if (currentToolCalls == null || currentToolCalls.isEmpty()) {
            return false;
        }

        List<Message> messages = memory.getMessages();
        if (messages.size() < 4) {
            return false;  // 消息太少，无法判断
        }

        // 检查最近 3 条助手消息中的工具调用
        int recentAssistantCount = 0;
        for (int i = messages.size() - 1; i >= 0 && recentAssistantCount < 3; i--) {
            Message msg = messages.get(i);
            if (msg.getRole() == Message.Role.ASSISTANT && msg.getToolCalls() != null) {
                List<Message.ToolCall> previousToolCalls = msg.getToolCalls();
                
                // 检查是否有相同的工具调用（工具名和参数都相同）
                for (Message.ToolCall currentCall : currentToolCalls) {
                    for (Message.ToolCall previousCall : previousToolCalls) {
                        if (currentCall.getFunction() != null && previousCall.getFunction() != null) {
                            String currentName = currentCall.getFunction().getName();
                            String currentArgs = currentCall.getFunction().getArguments();
                            String previousName = previousCall.getFunction().getName();
                            String previousArgs = previousCall.getFunction().getArguments();
                            
                            if (currentName != null && currentName.equals(previousName) &&
                                currentArgs != null && currentArgs.equals(previousArgs)) {
                                log.warn("🔄 Detected repeated tool call: {} with args: {}", 
                                        currentName, currentArgs);
                                return true;
                            }
                        }
                    }
                }
                
                recentAssistantCount++;
            }
        }

        return false;
    }

    /**
     * 从工具执行结果中提取答案
     * 当 LLM 没有返回内容时，尝试从工具执行结果中提取答案
     */
    private String extractAnswerFromToolResults() {
        List<Message> messages = memory.getMessages();
        if (messages.size() < 2) {
            return null;
        }

        // 获取用户的问题
        String userQuestion = "";
        for (Message msg : messages) {
            if (msg.getRole() == Message.Role.USER && msg.getContent() != null) {
                userQuestion = msg.getContent().toLowerCase();
                break;
            }
        }

        if (userQuestion.isEmpty()) {
            return null;
        }

        // 检查最近的工具执行结果
        for (int i = messages.size() - 1; i >= 0 && i >= messages.size() - 5; i--) {
            Message msg = messages.get(i);
            if (msg.getRole() == Message.Role.TOOL && msg.getContent() != null) {
                String toolResult = msg.getContent();

                // 如果用户问的是页面标题
                if (userQuestion.contains("标题") || userQuestion.contains("title")) {
                    String title = extractTitle(toolResult.toLowerCase());
                    if (title != null) {
                        return "页面标题是：" + title;
                    }
                    // 尝试从完整结果中提取
                    if (toolResult.contains("Page title:")) {
                        int idx = toolResult.indexOf("Page title:");
                        String remaining = toolResult.substring(idx + "Page title:".length()).trim();
                        if (!remaining.isEmpty()) {
                            String title2 = remaining.split("\n")[0].trim();
                            return "页面标题是：" + title2;
                        }
                    }
                }

                // 如果用户问的是内容
                if (userQuestion.contains("内容") || userQuestion.contains("content") ||
                    userQuestion.contains("提取") || userQuestion.contains("extract")) {
                    if (toolResult.contains("Extracted content:")) {
                        int idx = toolResult.indexOf("Extracted content:");
                        String content = toolResult.substring(idx + "Extracted content:".length()).trim();
                        if (!content.isEmpty()) {
                            // 限制长度
                            if (content.length() > 200) {
                                content = content.substring(0, 200) + "...";
                            }
                            return "提取的内容是：" + content;
                        }
                    }
                }
            }
        }

        return null;
    }

    /**
     * 获取 LLM 服务（子类需要实现）
     */
    protected abstract com.openmanus.domain.llm.LLMService getLLMService();

    /**
     * 清理资源 - 对应 Python: ToolCallAgent.cleanup()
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