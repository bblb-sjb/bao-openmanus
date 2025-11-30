package com.openmanus.domain.agent;

import com.openmanus.domain.memory.Message;

import java.util.concurrent.CompletableFuture;

/**
 * Agent 接口 - 对应 Python 版本的 app/agent/base.py BaseAgent
 *
 * 定义 Agent 的基本行为
 */
public interface Agent {

    /**
     * 运行 Agent - 对应 Python: BaseAgent.run()
     *
     * @param request 用户请求
     * @return 执行结果
     */
    CompletableFuture<String> run(String request);

    /**
     * 执行单步 - 对应 Python: BaseAgent.step()
     *
     * @return 单步执行结果
     */
    CompletableFuture<String> step();

    /**
     * 更新记忆 - 对应 Python: BaseAgent.update_memory()
     */
    void updateMemory(Message.Role role, String content, String base64Image);

    /**
     * 清理资源 - 对应 Python: BaseAgent.cleanup()
     */
    CompletableFuture<Void> cleanup();
}