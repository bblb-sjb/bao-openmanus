package com.openmanus.domain.agent;

import com.openmanus.domain.memory.Memory;
import lombok.extern.slf4j.Slf4j;

import java.util.concurrent.CompletableFuture;

/**
 * 虚拟线程版本的 ReAct Agent
 * 
 * 继承 VirtualThreadAgent，使用虚拟线程执行循环
 */
@Slf4j
public abstract class VirtualThreadReActAgent extends VirtualThreadAgent {

    public VirtualThreadReActAgent() {
        super();
    }

    protected VirtualThreadReActAgent(Memory memory) {
        super(memory);
    }

    /**
     * 思考 - 对应 Python: ReActAgent.think()
     */
    public abstract CompletableFuture<Boolean> think();

    /**
     * 行动 - 对应 Python: ReActAgent.act()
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