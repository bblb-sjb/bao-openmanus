package com.openmanus.domain.memory;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * 全局记忆管理器，支持从外部注册 Memory 供应者。
 *
 * 默认情况下返回内存实现，基础设施层可以在应用启动时注册
 * Redis/Conversation 等持久化实现。
 */
public final class MemoryManager {

    private static volatile Supplier<Memory> memorySupplier = () -> new MemoryImpl();

    private MemoryManager() {
        // utility
    }

    /**
     * 注册 Memory 供应者。
     */
    public static void registerMemorySupplier(Supplier<Memory> supplier) {
        memorySupplier = supplier != null ? supplier : () -> new MemoryImpl();
    }

    /**
     * 创建 Memory 实例。如果没有注册供应者，则回退到内存实现。
     */
    public static Memory createMemory() {
        Supplier<Memory> supplier = memorySupplier;
        Memory memory = supplier.get();
        return memory != null ? memory : new MemoryImpl();
    }

    /**
     * 工具方法：为需要唯一上下文的 Memory 生成随机 ID。
     */
    public static String generateConversationId() {
        return UUID.randomUUID().toString();
    }
}

