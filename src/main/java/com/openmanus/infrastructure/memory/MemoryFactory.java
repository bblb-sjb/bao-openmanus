package com.openmanus.infrastructure.memory;

import com.openmanus.domain.memory.Memory;
import com.openmanus.domain.memory.MemoryImpl;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Memory 工厂 - 根据配置创建合适的 Memory 实现
 *
 * 设计说明：
 * - conversationId 作为参数传入，而不是存储在 Memory 中
 * - 这样同一个 Memory 实例可以用于不同的对话
 */
@Slf4j
@Component
public class MemoryFactory {

    @Autowired(required = false)
    private ConversationService conversationService;

    @Value("${openmanus.memory.max-messages:100}")
    private int maxMessages;

    @Value("${openmanus.memory.redis-enabled:false}")
    private boolean redisEnabled;

    /**
     * 创建 Memory 实例
     *
     * @param conversationId 对话ID，如果为 null 则使用内存存储
     * @return Memory 实例
     */
    public Memory createMemory(String conversationId) {
        if (redisEnabled && conversationService != null) {
            log.debug("Creating ConversationMemory with conversationId: {}", conversationId);
            return new ConversationMemory(conversationService, conversationId, maxMessages);
        } else {
            log.debug("Creating MemoryImpl (in-memory)");
            return new MemoryImpl(maxMessages);
        }
    }

    /**
     * 创建 Memory 实例（使用用户ID获取对话ID）
     *
     * @param userId 用户ID
     * @return Memory 实例
     */
    public Memory createMemoryForUser(String userId) {
        if (redisEnabled && conversationService != null) {
            String conversationId = conversationService.getOrCreateConversationId(userId);
            log.info("Creating ConversationMemory for user: {} with conversationId: {}", userId, conversationId);
            return new ConversationMemory(conversationService, conversationId, maxMessages);
        } else {
            log.info("Creating MemoryImpl (in-memory) for user: {}", userId);
            return new MemoryImpl(maxMessages);
        }
    }
}

