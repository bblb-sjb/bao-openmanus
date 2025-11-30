package com.openmanus;

import com.openmanus.domain.agent.ManusAgent;
import com.openmanus.domain.llm.LLMService;
import com.openmanus.domain.tool.impl.BrowserTool;
import com.openmanus.domain.tool.impl.TerminateTool;
import com.openmanus.infrastructure.config.OpenManusConfig;
import com.openmanus.infrastructure.llm.LangChain4jLLMService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

import java.util.Scanner;
import java.util.concurrent.CompletableFuture;

/**
 * OpenManus Java 版本主入口 - 对应 Python 版本的 main.py
 *
 * 提供命令行交互界面，运行 Agent
 */
@Slf4j
@SpringBootApplication
@EnableConfigurationProperties(OpenManusConfig.class)
public class OpenManusApplication implements CommandLineRunner {

    @Autowired
    private OpenManusConfig config;

    private ManusAgent agent;

    public static void main(String[] args) {
        SpringApplication.run(OpenManusApplication.class, args);
    }

    @Override
    public void run(String... args) throws Exception {
        log.info("Starting OpenManus Java Edition...");

        // 创建 LLM 服务 - 对应 Python: LLM()
        LLMService llmService = createLLMService();

        // 创建 Manus Agent - 对应 Python: Manus.create()
        // 注意：这里使用递归方案（ManusAgent）
        // 如果需要虚拟线程方案，可以改为：
        // CompletableFuture<VirtualThreadManusAgent> agentFuture = VirtualThreadManusAgent.create(...)
        CompletableFuture<ManusAgent> agentFuture = ManusAgent.create(
                llmService,
                config.getAgent().getWorkspaceRoot() != null ?
                        config.getAgent().getWorkspaceRoot() : "./workspace"
        );

        agent = agentFuture.join();

        // 添加工具 - 对应 Python: Manus.available_tools
        // 工具代码完全兼容两种方案，无需修改
        agent.getAvailableTools().addTools(
                new BrowserTool(),
                new TerminateTool()
                // 可以添加更多工具
        );

        log.info("Manus Agent initialized. Ready to assist!");

        // 命令行交互 - 对应 Python: main() 中的 while 循环
        runCommandLineInterface();

        // 清理资源
        cleanup();
    }

    /**
     * 创建 LLM 服务
     */
    private LLMService createLLMService() {
        // 检查是否有 Vision 模型配置
        if (config.getLlm().getVision() != null &&
                config.getLlm().getVision().getApiKey() != null) {
            // 使用 Vision 模型配置
            return new LangChain4jLLMService(
                    config.getLlm().getApiKey(),
                    config.getLlm().getModel(),
                    config.getLlm().getBaseUrl(),
                    config.getLlm().getProvider(),
                    config.getLlm().getMaxTokens(),
                    config.getLlm().getTemperature(),
                    config.getLlm().getVision().getApiKey(),
                    config.getLlm().getVision().getModel(),
                    config.getLlm().getVision().getBaseUrl(),
                    config.getLlm().getVision().getProvider(),
                    config.getLlm().getVision().getMaxTokens(),
                    config.getLlm().getVision().getTemperature()
            );
        } else {
            // 仅使用主 LLM 配置
            return new LangChain4jLLMService(
                    config.getLlm().getApiKey(),
                    config.getLlm().getModel(),
                    config.getLlm().getBaseUrl(),
                    config.getLlm().getProvider(),
                    config.getLlm().getMaxTokens(),
                    config.getLlm().getTemperature()
            );
        }
    }

    /**
     * 运行命令行交互界面 - 对应 Python: main() 中的交互循环
     */
    private void runCommandLineInterface() {
        Scanner scanner = new Scanner(System.in);

        log.info("\n=== OpenManus Java Edition ===");
        log.info("Type 'exit' or 'quit' to stop.\n");

        while (true) {
            System.out.print("You: ");
            String userInput = scanner.nextLine().trim();

            if (userInput.isEmpty()) {
                continue;
            }

            // 检查退出命令
            if (userInput.equalsIgnoreCase("exit") ||
                    userInput.equalsIgnoreCase("quit")) {
                log.info("Goodbye!");
                break;
            }

            try {
                // 运行 Agent - 对应 Python: result = await agent.run(user_input)
                log.info("Processing your request...");
                CompletableFuture<String> future = agent.run(userInput);
                String result = future.join();

                // 输出结果 - 对应 Python: print(f"Manus: {result}")
                System.out.println("\nManus: " + result + "\n");
            } catch (Exception e) {
                log.error("Error processing request", e);
                System.out.println("\nError: " + e.getMessage() + "\n");
            }
        }

        scanner.close();
    }

    /**
     * 清理资源 - 对应 Python: await agent.cleanup()
     */
    private void cleanup() {
        log.info("Cleaning up resources...");
        if (agent != null) {
            agent.cleanup().join();
        }
        log.info("Cleanup complete.");
    }
}