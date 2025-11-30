package com.openmanus.domain.agent;

import com.openmanus.domain.llm.LLMService;
import com.openmanus.domain.tool.ToolCollection;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;

/**
 * Manus Agent - 对应 Python 版本的 app/agent/manus.py Manus
 *
 * 主要的通用智能体实现，支持多种工具包括浏览器、Python 执行、文件操作等
 * 
 * 继承关系：ManusAgent → ToolCallAgent → ReActAgent → BaseAgent
 * 使用递归方案（executeLoop）实现循环
 * 
 * 如果需要虚拟线程方案，可以创建 VirtualThreadManusAgent 继承 VirtualThreadToolCallAgent
 */
@Slf4j
public class ManusAgent extends ToolCallAgent {

    private final LLMService llmService;
    private final String workspaceRoot;

    public ManusAgent(LLMService llmService, String workspaceRoot) {
        this.llmService = llmService;
        this.workspaceRoot = workspaceRoot;

        // 初始化 Agent 属性 - 对应 Python: Manus.__init__()
        this.name = "Manus";
        this.description = "A versatile agent that can solve various tasks using multiple tools";

        // 设置系统提示词 - 对应 Python: Manus.system_prompt
        this.systemPrompt = String.format(
                "You are OpenManus, an all-capable AI assistant, aimed at solving any task presented by the user. " +
                        "You have various tools at your disposal that you can call upon to efficiently complete complex requests. " +
                        "Whether it's programming, information retrieval, file processing, web browsing, or human interaction (only for extreme cases), you can handle it all.\n" +
                        "The initial directory is: %s",
                workspaceRoot
        );

        // 设置下一步提示词 - 对应 Python: Manus.next_step_prompt
        this.nextStepPrompt = "Based on user needs, proactively select the most appropriate tool or combination of tools. " +
                "For complex tasks, you can break down the problem and use different tools step by step to solve it. " +
                "After using each tool, clearly explain the execution results and suggest the next steps.\n\n" +
                "CRITICAL: For multi-step tasks (tasks with '然后', '接着', '再', 'and then', etc.), you MUST complete ALL steps in order:\n" +
                "1. Complete the first step fully before moving to the next step\n" +
                "2. Verify each step is completed successfully before proceeding\n" +
                "3. Do NOT skip steps or assume they are done\n" +
                "4. For search tasks, you MUST follow these exact steps (RECOMMENDED - simpler method):\n" +
                "   a. Construct the search URL directly: For Baidu, use 'https://www.baidu.com/s?wd=SEARCH_KEYWORDS' where SEARCH_KEYWORDS should be URL-encoded (e.g., 'Java%20虚拟线程' for 'Java 虚拟线程')\n" +
                "   b. Use 'go_to_url' to navigate directly to the search results page using the constructed URL\n" +
                "   c. Use 'wait' action to wait for search results to load (usually 2-3 seconds)\n" +
                "   d. Use 'extract_content' to extract the search results from the results page\n" +
                "   e. Parse the extracted content to find the requested information (e.g., first 3 titles)\n" +
                "   ALTERNATIVE (if direct URL doesn't work): Navigate to search page → input_text → click_element → wait → extract_content\n" +
                "5. Only use the `terminate` tool when ALL steps are truly completed and you have the final answer\n\n" +
                "IMPORTANT: When you have completed the user's task and have the answer, you should:\n" +
                "1. Return the final answer directly in your response content (without calling tools)\n" +
                "2. OR use the `terminate` tool to explicitly end the task\n" +
                "Do NOT use `terminate` or claim the task is complete if you haven't actually completed all required steps.\n\n" +
                "If you want to stop the interaction at any point, use the `terminate` tool/function call.";

        this.maxSteps = 20;
        this.maxObserve = 10000;

        // 初始化工具集合 - 对应 Python: Manus.available_tools
        this.availableTools = new ToolCollection();
        // 注意：实际工具会在后续添加，这里先初始化空集合

        // 特殊工具名称 - 对应 Python: Manus.special_tool_names
        this.specialToolNames = new ArrayList<>();
        this.specialToolNames.add("terminate");
    }

    @Override
    protected LLMService getLLMService() {
        return llmService;
    }

    /**
     * 工厂方法创建 ManusAgent - 对应 Python: Manus.create()
     */
    public static CompletableFuture<ManusAgent> create(LLMService llmService, String workspaceRoot) {
        ManusAgent agent = new ManusAgent(llmService, workspaceRoot);
        // 这里可以初始化 MCP 服务器等（对应 Python 的 initialize_mcp_servers）
        return CompletableFuture.completedFuture(agent);
    }

    /**
     * 重写 run 方法，确保清理资源 - 对应 Python: ToolCallAgent.run()
     */
    @Override
    public CompletableFuture<String> run(String request) {
        return super.run(request)
                .whenComplete((result, ex) -> {
                    if (ex != null) {
                        log.error("Agent run failed", ex);
                    }
                    // 注意：这里不立即清理，因为可能还有后续交互
                    // 清理在应用关闭时进行
                });
    }
}