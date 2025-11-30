package com.openmanus.domain.agent;

import com.openmanus.domain.memory.Memory;
import com.openmanus.domain.memory.Message;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Slf4j
public abstract class VirtualThreadAgent extends BaseAgent {

    /**
     * 虚拟线程执行器 - 供子类使用
     * 
     * 最佳实践：
     * 1. 如果 step() 内部是阻塞 I/O（网络请求、数据库查询等），应该直接同步执行，
     *    不要再用 supplyAsync，因为已经在虚拟线程中了
     * 2. 如果确实需要异步（例如并行执行多个操作），使用此执行器：
     *    CompletableFuture.supplyAsync(..., VIRTUAL_EXECUTOR)
     */
    protected static final ExecutorService VIRTUAL_EXECUTOR =
            Executors.newVirtualThreadPerTaskExecutor();

    public VirtualThreadAgent() {
        super();
    }

    protected VirtualThreadAgent(Memory memory) {
        super(memory);
    }

    @Override
    public CompletableFuture<String> run(String request) {
        // 桥接：外部看到的是 Future，内部跑在虚拟线程上
        return CompletableFuture.supplyAsync(
                () -> runSyncLogic(request),
                VIRTUAL_EXECUTOR
        );
    }

    private String runSyncLogic(String request) {
        if (state != AgentState.IDLE) {
            throw new IllegalStateException("Cannot run agent from state: " + state);
        }

        if (request != null && !request.trim().isEmpty()) {
            updateMemory(Message.Role.USER, request, null);
        }

        AgentState previousState = this.state;
        this.state = AgentState.RUNNING;
        this.currentStep = 0;

        List<String> results = new ArrayList<>();

        try {
            while (currentStep < maxSteps && state != AgentState.FINISHED) {
                // 0. 响应中断（处理取消操作）
                if (Thread.currentThread().isInterrupted()) {
                    throw new InterruptedException("Execution interrupted");
                }

                currentStep++;
                log.info("Executing step {}/{} in VirtualThread: {}",
                        currentStep, maxSteps, Thread.currentThread());

                // 1. 卡住检测
                if (isStuck()) {
                    handleStuckState();
                }

                // 2. 核心逻辑：同步写法，异步执行
                // join() 会挂起虚拟线程，释放物理线程，直到 step() 的 Future 完成
                String stepResult = step().join();

                results.add("Step " + currentStep + ": " + stepResult);
            }

            if (currentStep >= maxSteps && state != AgentState.FINISHED) {
                results.add("Terminated: Reached max steps (" + maxSteps + ")");
                state = AgentState.IDLE;
            }

            return String.join("\n", results);

        } catch (Exception e) {
            this.state = AgentState.ERROR;
            // 获取真实的业务异常
            Throwable cause = (e instanceof CompletionException) ? e.getCause() : e;
            log.error("Agent execution failed", cause);

            // 抛出运行时异常，让外部的 CompletableFuture 捕获到 exceptionally 中
            throw new RuntimeException(cause.getMessage(), cause);

        } finally {
            // 恢复状态
            if (this.state != AgentState.ERROR) {
                this.state = previousState;
            }
        }
    }
}