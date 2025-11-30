package com.openmanus.infrastructure.memory;

import com.openmanus.domain.memory.MemoryManager;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 在应用启动时将 MemoryFactory 注册到 MemoryManager，
 * 让 BaseAgent 可以自动获得 Redis/Conversation 记忆实现。
 */
@Component
@RequiredArgsConstructor
public class MemoryProviderConfig {

    private final MemoryFactory memoryFactory;

    @PostConstruct
    public void registerMemorySupplier() {
        MemoryManager.registerMemorySupplier(
                () -> memoryFactory.createMemory(MemoryManager.generateConversationId())
        );
    }
}

