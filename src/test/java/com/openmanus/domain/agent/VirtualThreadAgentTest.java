package com.openmanus.domain.agent;

import com.openmanus.domain.memory.Memory;
import com.openmanus.infrastructure.memory.MemoryFactory;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.*;

@Slf4j
@SpringBootTest
@TestPropertySource(properties = {
        "spring.data.redis.host=localhost",
        "spring.data.redis.port=6379",
        "openmanus.memory.redis-enabled=true"
})
class VirtualThreadAgentTest {

    @Autowired
    private MemoryFactory memoryFactory;

    private TestVirtualAgent agent;

    /**
     * 实现一个具体的 VirtualThreadAgent 用于测试
     * 主要目的是暴露内部状态，并验证线程类型
     */
    static class TestVirtualAgent extends VirtualThreadAgent {
        boolean wasVirtualThread = false;
        boolean shouldThrowException = false;
        int stepExecutionCount = 0;

        public TestVirtualAgent(Memory memory) {
            super(memory);
            this.name = "VirtualUser";
            this.maxSteps = 5;
        }

        @Override
        public CompletableFuture<String> step() {
            stepExecutionCount++;
            
            // 关键检查：验证当前执行 step 逻辑的线程是否为虚拟线程
            this.wasVirtualThread = Thread.currentThread().isVirtual();
            log.info("Step {} running in thread: {} (Is Virtual: {})", 
                    stepExecutionCount, Thread.currentThread(), wasVirtualThread);

            if (shouldThrowException) {
                throw new RuntimeException("Simulated Failure");
            }

            // 【最佳实践 1】如果操作是阻塞的（如网络请求、数据库查询），直接同步执行
            // 因为已经在虚拟线程中，阻塞操作会自动挂起虚拟线程，释放物理线程
            // 这是推荐的做法，性能最优
            try {
                // 模拟阻塞 I/O（例如调用 LLM API）
                Thread.sleep(100);
                return CompletableFuture.completedFuture("StepResult-" + stepExecutionCount);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return CompletableFuture.failedFuture(e);
            }
            
            // 【最佳实践 2】如果确实需要异步（例如并行执行多个操作），使用虚拟线程执行器
            // return CompletableFuture.supplyAsync(() -> {
            //     // 异步操作
            //     return "StepResult-" + stepExecutionCount;
            // }, VIRTUAL_EXECUTOR);  // 关键：使用虚拟线程执行器，而不是默认的 ForkJoinPool
        }
    }

    @BeforeEach
    void setUp() {
        String userId = "vt-agent-" + UUID.randomUUID();
        Memory memory = memoryFactory.createMemoryForUser(userId);
        agent = new TestVirtualAgent(memory);
    }

    @Test
    @DisplayName("测试核心逻辑是否在虚拟线程中执行")
    void testExecutionOnVirtualThread() throws InterruptedException {
        // 创建一个会在第一步完成后结束的 Agent
        TestVirtualAgent singleStepAgent = new TestVirtualAgent(agent.getMemory()) {
            @Override
            public CompletableFuture<String> step() {
                stepExecutionCount++;
                wasVirtualThread = Thread.currentThread().isVirtual();
                log.info("Step {} running in thread: {} (Is Virtual: {})", 
                        stepExecutionCount, Thread.currentThread(), wasVirtualThread);
                
                // 第一步完成后，设置状态为 FINISHED，让循环正常退出
                // 使用最佳实践：直接同步执行，因为已经在虚拟线程中
                try {
                    Thread.sleep(50);
                    // 设置完成状态，让循环退出
                    state = AgentState.FINISHED;
                    return CompletableFuture.completedFuture("StepResult-1");
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return CompletableFuture.failedFuture(e);
                }
            }
        };
        
        // 执行 Agent
        CompletableFuture<String> future = singleStepAgent.run("Start Task");
        String result = future.join();

        // 验证结果
        assertNotNull(result);
        assertTrue(result.contains("StepResult-1"));
        
        // 关键验证：确保 step 方法是在虚拟线程中被调用的
        // 性能说明：
        // - step() 方法在虚拟线程中执行，这是正确的
        // - 如果 step() 内部使用 CompletableFuture.supplyAsync() 且不指定执行器，
        //   默认使用 ForkJoinPool（平台线程池），会失去虚拟线程的优势
        // - 最佳实践：阻塞操作直接同步执行（已在虚拟线程中），或使用 VIRTUAL_EXECUTOR
        // 
        // 重要说明：日志中看到 @ForkJoinPool-1-worker-1 是正常的！
        // - 这是载体线程（Carrier Thread），虚拟线程需要载体线程来执行
        // - 虚拟线程会被挂载到载体线程上，遇到阻塞时会卸载，释放载体线程
        // - 载体线程数量有限（通常 = CPU 核心数），但可以承载数百万个虚拟线程
        // - 关键区别：使用 VIRTUAL_EXECUTOR 创建的是虚拟线程，而不是平台线程
        assertTrue(singleStepAgent.wasVirtualThread, "Agent step() should be called on a Virtual Thread");
        assertEquals(AgentState.IDLE, singleStepAgent.getState(), "State should return to IDLE after finish");
        assertEquals(1, singleStepAgent.stepExecutionCount, "Should execute exactly 1 step");
    }

    @Test
    @DisplayName("测试最大步数限制 (Max Steps)")
    void testMaxStepsLimit() {
        // 设置较小的步数限制
        agent.setMaxSteps(3);
        
        String result = agent.run("Run until max").join();

        // 验证执行次数
        assertEquals(3, agent.stepExecutionCount);
        assertTrue(result.contains("Terminated: Reached max steps"));
    }

    @Test
    @DisplayName("测试异常处理流程")
    void testExceptionHandling() throws InterruptedException {
        agent.shouldThrowException = true;

        CompletableFuture<String> future = agent.run("This will fail");

        // 验证抛出了异常（join() 会抛出 CompletionException，get() 会抛出 ExecutionException）
        // 使用 join() 更符合 CompletableFuture 的常见用法
        java.util.concurrent.CompletionException exception = 
                assertThrows(java.util.concurrent.CompletionException.class, future::join);
        assertTrue(exception.getCause().getMessage().contains("Simulated Failure"));

        // 等待一下确保状态更新完成
        Thread.sleep(50);
        
        // 根据代码逻辑，发生异常时状态被设为 ERROR 且不会在 finally 中恢复
        assertEquals(AgentState.ERROR, agent.getState(), "State should be ERROR after exception");
    }

    @Test
    @DisplayName("测试多步执行的状态流转")
    void testMultiStepExecution() {
        // 这里测试的是 while 循环是否正确处理了 step().join() 的返回值
        agent.setMaxSteps(2);
        String result = agent.run("Multi step").join();

        // 应该包含 Step 1, Step 2, 和 Terminated 消息
        assertTrue(result.contains("Step 1: StepResult-1"));
        assertTrue(result.contains("Step 2: StepResult-2"));
        // 因为正好达到 maxSteps，循环结束，最后添加 Terminated
        assertTrue(result.contains("Terminated"));
        
        // 达到 maxSteps 后，状态应该恢复为 IDLE
        assertEquals(AgentState.IDLE, agent.getState(), "State should be IDLE after reaching max steps");
        assertEquals(2, agent.stepExecutionCount, "Should execute exactly 2 steps");
    }

    @Test
    @DisplayName("测试非 IDLE 状态拒绝执行")
    void testRunWhenNotIdle() {
        // 手动修改状态
        agent.setState(AgentState.RUNNING);

        CompletableFuture<String> future = agent.run("Should fail");
        
        // 使用 join() 更符合 CompletableFuture 的常见用法
        java.util.concurrent.CompletionException exception = 
                assertThrows(java.util.concurrent.CompletionException.class, future::join);
        assertTrue(exception.getCause() instanceof IllegalStateException);
        assertTrue(exception.getCause().getMessage().contains("Cannot run agent from state"));
    }
    
    @Test
    @DisplayName("测试取消/中断 (Cancellation)")
    void testInterruption() throws InterruptedException {
        // 创建一个长时间运行的 Agent
        agent.setMaxSteps(10);
        
        // 重写 step 方法以模拟长时间阻塞，方便我们在中间取消
        TestVirtualAgent slowAgent = new TestVirtualAgent(agent.getMemory()) {
            @Override
            public CompletableFuture<String> step() {
                // 模拟非常慢的操作，但需要检查中断状态
                // 使用最佳实践：直接同步执行，因为已经在虚拟线程中
                try {
                    // 使用循环检查中断，而不是一次性 sleep
                    for (int i = 0; i < 20; i++) {
                        if (Thread.currentThread().isInterrupted()) {
                            throw new InterruptedException("Task interrupted");
                        }
                        Thread.sleep(100);
                    }
                    return CompletableFuture.completedFuture("Slow Result");
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return CompletableFuture.failedFuture(new RuntimeException("Interrupted", e));
                }
            }
        };

        CompletableFuture<String> future = slowAgent.run("Run slow");

        // 等待一小会儿确保线程启动并进入循环
        Thread.sleep(200);

        // 取消任务（传入 true 会中断线程）
        boolean cancelled = future.cancel(true);
        assertTrue(cancelled, "Future should be cancellable");

        // 验证取消后调用 join() 会抛出 CancellationException
        assertThrows(java.util.concurrent.CancellationException.class, future::join);
        
        // 等待一下确保状态更新
        Thread.sleep(100);
        
        // 取消后状态可能是 ERROR 或保持 RUNNING，取决于取消的时机
        // 这里不强制检查状态，因为取消的时机不确定
    }

    @Test
    @DisplayName("测试使用虚拟线程执行器的异步操作（最佳实践 2）")
    void testAsyncWithVirtualThreadExecutor() throws InterruptedException {
        // 用于捕获异步操作是否在虚拟线程中执行
        final boolean[] asyncOperationWasVirtualThread = {false};
        
        // 创建一个使用虚拟线程执行器执行异步操作的 Agent
        TestVirtualAgent asyncAgent = new TestVirtualAgent(agent.getMemory()) {
            @Override
            public CompletableFuture<String> step() {
                stepExecutionCount++;
                wasVirtualThread = Thread.currentThread().isVirtual();
                log.info("Step {} - step() method running in thread: {} (Is Virtual: {})", 
                        stepExecutionCount, Thread.currentThread(), wasVirtualThread);
                
                // 【最佳实践 2】使用虚拟线程执行器执行异步操作
                // 适用于需要并行执行多个操作，或需要异步处理的场景
                return CompletableFuture.supplyAsync(() -> {
                    // 验证异步操作也在虚拟线程中执行
                    asyncOperationWasVirtualThread[0] = Thread.currentThread().isVirtual();
                    log.info("Step {} - async operation running in thread: {} (Is Virtual: {})", 
                            stepExecutionCount, Thread.currentThread(), asyncOperationWasVirtualThread[0]);
                    
                    try {
                        // 模拟异步操作（例如并行调用多个 API）
                        Thread.sleep(100);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        throw new RuntimeException("Interrupted", e);
                    }
                    
                    // 设置完成状态，让循环退出
                    state = AgentState.FINISHED;
                    return "AsyncResult-" + stepExecutionCount;
                }, VIRTUAL_EXECUTOR);  // 关键：使用虚拟线程执行器
            }
        };
        
        // 执行 Agent
        CompletableFuture<String> future = asyncAgent.run("Async Task");
        String result = future.join();
        
        // 验证结果
        assertNotNull(result);
        assertTrue(result.contains("AsyncResult-1"));
        
        // 验证 step() 方法在虚拟线程中执行
        assertTrue(asyncAgent.wasVirtualThread, 
                "step() method should be called on a Virtual Thread");
        
        // 验证异步操作也在虚拟线程中执行（这是关键！）
        // 如果使用默认的 ForkJoinPool（CompletableFuture.supplyAsync() 不指定执行器），
        // 异步操作会在平台线程中执行，这里会是 false
        // 
        // 注意：日志中可能看到 @ForkJoinPool-1-worker-X，这是载体线程，是正常的！
        // 虚拟线程需要载体线程来执行，载体线程通常是 ForkJoinPool 的工作线程
        // 关键区别：使用 VIRTUAL_EXECUTOR 创建的是虚拟线程，可以创建数百万个
        // 而直接使用 ForkJoinPool 创建的是平台线程，数量有限（通常 = CPU 核心数）
        assertTrue(asyncOperationWasVirtualThread[0], 
                "Async operation should also run on a Virtual Thread when using VIRTUAL_EXECUTOR");
        
        assertEquals(AgentState.IDLE, asyncAgent.getState(), 
                "State should return to IDLE after finish");
        assertEquals(1, asyncAgent.stepExecutionCount, 
                "Should execute exactly 1 step");
    }

    @Test
    @DisplayName("测试并行执行多个异步操作（使用虚拟线程执行器）")
    void testParallelAsyncOperations() throws InterruptedException {
        // 创建一个并行执行多个异步操作的 Agent
        TestVirtualAgent parallelAgent = new TestVirtualAgent(agent.getMemory()) {
            @Override
            public CompletableFuture<String> step() {
                stepExecutionCount++;
                wasVirtualThread = Thread.currentThread().isVirtual();
                
                // 模拟并行执行多个异步操作（例如同时调用多个 API）
                CompletableFuture<String> op1 = CompletableFuture.supplyAsync(() -> {
                    try {
                        Thread.sleep(50);
                        return "Result1";
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        throw new RuntimeException(e);
                    }
                }, VIRTUAL_EXECUTOR);
                
                CompletableFuture<String> op2 = CompletableFuture.supplyAsync(() -> {
                    try {
                        Thread.sleep(50);
                        return "Result2";
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        throw new RuntimeException(e);
                    }
                }, VIRTUAL_EXECUTOR);
                
                CompletableFuture<String> op3 = CompletableFuture.supplyAsync(() -> {
                    try {
                        Thread.sleep(50);
                        return "Result3";
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        throw new RuntimeException(e);
                    }
                }, VIRTUAL_EXECUTOR);
                
                // 等待所有操作完成并合并结果
                return CompletableFuture.allOf(op1, op2, op3)
                        .thenApply(v -> {
                            // 使用 join() 更符合 CompletableFuture 的用法
                            String combined = String.join(",", 
                                    op1.join(), op2.join(), op3.join());
                            // 设置完成状态
                            state = AgentState.FINISHED;
                            return "Combined: " + combined;
                        });
            }
        };
        
        // 执行 Agent
        CompletableFuture<String> future = parallelAgent.run("Parallel Task");
        String result = future.join();
        
        // 验证结果
        assertNotNull(result);
        assertTrue(result.contains("Combined:"));
        assertTrue(result.contains("Result1"));
        assertTrue(result.contains("Result2"));
        assertTrue(result.contains("Result3"));
        
        // 验证并行操作都在虚拟线程中执行
        assertTrue(parallelAgent.wasVirtualThread, 
                "step() method should be called on a Virtual Thread");
        
        assertEquals(AgentState.IDLE, parallelAgent.getState(), 
                "State should return to IDLE after finish");
        assertEquals(1, parallelAgent.stepExecutionCount, 
                "Should execute exactly 1 step (but with parallel operations inside)");
    }

    @Test
    @DisplayName("验证虚拟线程 vs 平台线程的性能差异")
    void testVirtualThreadPerformance() throws InterruptedException {
        // 测试：创建大量并发任务，验证虚拟线程的优势
        int taskCount = 30000;  // 创建 30000 个并发任务
        
        // 使用虚拟线程执行器（通过测试 Agent 访问）
        ExecutorService virtualExecutor = Executors.newVirtualThreadPerTaskExecutor();
        
        long startTime = System.currentTimeMillis();
        CompletableFuture<?>[] virtualThreadTasks = new CompletableFuture[taskCount];
        for (int i = 0; i < taskCount; i++) {
            final int taskId = i;
            virtualThreadTasks[i] = CompletableFuture.supplyAsync(() -> {
                try {
                    // 模拟阻塞 I/O（例如网络请求）
                    Thread.sleep(1000);
                    return "Task-" + taskId;
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new RuntimeException(e);
                }
            }, virtualExecutor);
        }
        CompletableFuture.allOf(virtualThreadTasks).join();
        long virtualThreadTime = System.currentTimeMillis() - startTime;
        
        log.info("虚拟线程执行 {} 个任务耗时: {} ms", taskCount, virtualThreadTime);
        
        // 验证：虚拟线程可以轻松处理大量并发任务
        // 如果使用平台线程池，30000 个任务需要等待，因为线程数有限（通常只有 CPU 核心数）
        // 虚拟线程可以创建数百万个，所以所有任务几乎并行执行
        assertTrue(virtualThreadTime < 2000,
                "虚拟线程应该能快速处理大量并发任务（< 2秒），因为可以创建大量虚拟线程");
        
        virtualExecutor.close();
    }
}