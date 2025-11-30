package com.openmanus.domain.agent;

import lombok.extern.slf4j.Slf4j;

import java.util.concurrent.CompletableFuture;

/**
 * ReAct Agent - 对应 Python 版本的 app/agent/react.py ReActAgent
 *
 * 实现 Think-Act 模式：
 * - think(): 思考下一步行动
 * - act(): 执行行动
 * - step(): 组合 think 和 act
 */
@Slf4j
public abstract class ReActAgent extends BaseAgent {

    /**
     * 思考 - 对应 Python: ReActAgent.think()
     *
     * 处理当前状态并决定下一步行动
     *
     * @return 是否应该执行行动
     */
    public abstract CompletableFuture<Boolean> think();

    /**
     * 行动 - 对应 Python: ReActAgent.act()
     *
     * 执行决定的行动
     *
     * @return 行动结果
     */
    public abstract CompletableFuture<String> act();

    /**
     * 执行单步：思考然后行动 - 对应 Python: ReActAgent.step()
     */
    @Override
    public CompletableFuture<String> step() {
        return think()
                .thenCompose(shouldAct -> {
                    if (!shouldAct) {
                        return CompletableFuture.completedFuture("Thinking complete - no action needed");
                    }
                    return act();
                });
    }
}