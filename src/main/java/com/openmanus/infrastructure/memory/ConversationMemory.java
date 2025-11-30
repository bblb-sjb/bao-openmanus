package com.openmanus.infrastructure.memory;

import com.openmanus.domain.memory.Memory;
import com.openmanus.domain.memory.Message;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.List;

/**
 * 对话记忆实现 - 使用 Redis 持久化对话历史
 *
 * 设计说明：
 * - conversationId 作为参数传入，而不是成员变量
 * - 这样同一个 Memory 实例可以用于不同的对话
 * - 更符合单一职责原则：Memory 只负责消息管理，不负责用户/会话管理
 */
@Slf4j
public class ConversationMemory implements Memory {

    private final ConversationService conversationService;
    private int maxMessages;

    /**
     * 当前对话ID - 由外部设置，而不是在构造函数中固定
     * 可以为 null，表示使用临时内存存储
     */
    private String conversationId;

    /**
     * 本地缓存 - 减少 Redis 访问
     * 注意：这是一个简单的缓存，不保证多实例一致性
     */
    private List<Message> localCache;
    private boolean cacheDirty = false;
    private boolean cacheInitialized = false;

    /**
     * 创建 ConversationMemory 实例
     *
     * @param conversationService 对话服务（可以为 null，表示不使用 Redis）
     * @param conversationId 对话ID，如果为 null 则使用内存存储（不持久化）
     * @param maxMessages 最大消息数量
     */
    public ConversationMemory(ConversationService conversationService, String conversationId, int maxMessages) {
        this.conversationService = conversationService;
        this.conversationId = conversationId;
        this.maxMessages = maxMessages;
        this.localCache = new ArrayList<>();
    }

    /**
     * 设置对话ID
     * 如果 conversationId 改变，会重新加载缓存
     */
    public void setConversationId(String conversationId) {
        if (this.conversationId != null && !this.conversationId.equals(conversationId)) {
            // 保存当前对话
            saveToRedis();
        }
        this.conversationId = conversationId;
        this.cacheInitialized = false;
        this.localCache.clear();
        this.cacheDirty = false;
    }

    /**
     * 获取当前对话ID
     */
    public String getConversationId() {
        return conversationId;
    }

    /**
     * 从 Redis 加载消息到本地缓存
     */
    private void loadFromRedis() {
        if (conversationService != null && conversationId != null && !cacheInitialized) {
            List<Message> messages = conversationService.getConversationHistory(conversationId);
            this.localCache = new ArrayList<>(messages);
            this.cacheDirty = false;
            this.cacheInitialized = true;
            log.debug("Loaded {} messages from Redis for conversation: {}", messages.size(), conversationId);
        }
    }

    /**
     * 保存到 Redis
     */
    private void saveToRedis() {
        if (conversationService != null && conversationId != null && cacheDirty) {
            conversationService.updateConversationHistory(conversationId, localCache, maxMessages);
            this.cacheDirty = false;
            log.debug("Saved {} messages to Redis for conversation: {}", localCache.size(), conversationId);
        }
    }

    @Override
    public void addMessage(Message message) {
        if (message == null) {
            return;
        }

        // 如果使用 Redis 且缓存未初始化，先加载
        if (conversationId != null && !cacheInitialized) {
            loadFromRedis();
        }

        localCache.add(message);

        // 如果超过限制，保留最近的 N 条消息
        if (localCache.size() > maxMessages) {
            localCache = new ArrayList<>(localCache.subList(
                    localCache.size() - maxMessages,
                    localCache.size()
            ));
        }

        cacheDirty = true;
        // 如果使用 Redis，立即保存；否则只保存在内存
        if (conversationId != null) {
            saveToRedis();
        }
    }

    @Override
    public void addMessages(List<Message> messages) {
        if (messages == null || messages.isEmpty()) {
            return;
        }

        // 如果使用 Redis 且缓存未初始化，先加载
        if (conversationId != null && !cacheInitialized) {
            loadFromRedis();
        }

        localCache.addAll(messages);

        // 如果超过限制，保留最近的 N 条消息
        if (localCache.size() > maxMessages) {
            localCache = new ArrayList<>(localCache.subList(
                    localCache.size() - maxMessages,
                    localCache.size()
            ));
        }

        cacheDirty = true;
        // 如果使用 Redis，立即保存；否则只保存在内存
        if (conversationId != null) {
            saveToRedis();
        }
    }

    @Override
    public List<Message> getMessages() {
        // 如果使用 Redis 且缓存未初始化，先加载
        if (conversationId != null && !cacheInitialized) {
            loadFromRedis();
        }

        // 如果缓存是脏的，先保存
        if (cacheDirty && conversationId != null) {
            saveToRedis();
        }

        // 返回副本，防止外部修改
        return new ArrayList<>(localCache);
    }

    @Override
    public void clear() {
        localCache.clear();
        cacheDirty = true;

        if (conversationService != null && conversationId != null) {
            conversationService.clearConversationHistory(conversationId);
            cacheDirty = false;
            cacheInitialized = false;
        }
    }

    @Override
    public List<Message> getRecentMessages(int n) {
        if (n <= 0) {
            return new ArrayList<>();
        }

        // 如果使用 Redis 且缓存未初始化，先加载
        if (conversationId != null && !cacheInitialized) {
            loadFromRedis();
        }

        if (localCache.isEmpty()) {
            return new ArrayList<>();
        }

        // 如果缓存是脏的，先保存
        if (cacheDirty && conversationId != null) {
            saveToRedis();
        }

        int start = Math.max(0, localCache.size() - n);
        return new ArrayList<>(localCache.subList(start, localCache.size()));
    }

    @Override
    public int getMaxMessages() {
        return maxMessages;
    }

    @Override
    public void setMaxMessages(int maxMessages) {
        this.maxMessages = maxMessages;
        // 如果当前消息数超过新的限制，需要截断
        if (localCache.size() > maxMessages) {
            localCache = new ArrayList<>(localCache.subList(
                    localCache.size() - maxMessages,
                    localCache.size()
            ));
            cacheDirty = true;
            if (conversationId != null) {
                saveToRedis();
            }
        }
    }

    /**
     * 刷新缓存（从 Redis 重新加载）
     */
    public void refresh() {
        if (conversationId != null) {
            saveToRedis();  // 先保存当前更改
            cacheInitialized = false;
            loadFromRedis();
        }
    }
}

