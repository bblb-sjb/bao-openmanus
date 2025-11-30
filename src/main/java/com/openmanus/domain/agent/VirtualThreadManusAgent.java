package com.openmanus.domain.agent;

import com.openmanus.domain.llm.LLMService;
import com.openmanus.domain.tool.ToolCollection;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * 虚拟线程版本的 Manus Agent
 * 
 * 继承 VirtualThreadToolCallAgent，使用虚拟线程执行循环
 * 实现逻辑与 ManusAgent 完全相同，只是继承关系不同
 */
@Slf4j
public class VirtualThreadManusAgent extends VirtualThreadToolCallAgent {

    private final LLMService llmService;
    private final String workspaceRoot;

    public VirtualThreadManusAgent(LLMService llmService, String workspaceRoot) {
        this.llmService = llmService;
        this.workspaceRoot = workspaceRoot;

        // 初始化 Agent 属性 - 与 ManusAgent 完全相同
        this.name = "Manus";
        this.description = "A versatile agent that can solve various tasks using multiple tools";

        // 设置系统提示词
        this.systemPrompt = String.format(
                "You are OpenManus, an all-capable AI assistant, aimed at solving any task presented by the user. " +
                "You have various tools at your disposal that you can call upon to efficiently complete complex requests. " +
                "Whether it's programming, information retrieval, file processing, web browsing, or human interaction (only for extreme cases), you can handle it all.\n" +
                "The initial directory is: %s",
                workspaceRoot
        );

        // 设置下一步提示词
        this.nextStepPrompt = "Based on user needs, proactively select the most appropriate tool or combination of tools. " +
                "For complex tasks, you can break down the problem and use different tools step by step to solve it. " +
                "After using each tool, clearly explain the execution results and suggest the next steps.\n\n" +
                "If you want to stop the interaction at any point, use the `terminate` tool/function call.";

        this.maxSteps = 20;
        this.maxObserve = 10000;

        // 初始化工具集合
        this.availableTools = new ToolCollection();

        // 特殊工具名称
        this.specialToolNames = new ArrayList<>();
        this.specialToolNames.add("terminate");
    }

    @Override
    protected LLMService getLLMService() {
        return llmService;
    }

    /**
     * 工厂方法创建 VirtualThreadManusAgent
     */
    public static CompletableFuture<VirtualThreadManusAgent> create(LLMService llmService, String workspaceRoot) {
        VirtualThreadManusAgent agent = new VirtualThreadManusAgent(llmService, workspaceRoot);
        // 这里可以初始化 MCP 服务器等
        return CompletableFuture.completedFuture(agent);
    }

    /**
     * 重写 run 方法，确保清理资源
     * 注意：VirtualThreadAgent 已经实现了 run() 方法，这里可以覆盖以添加额外逻辑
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