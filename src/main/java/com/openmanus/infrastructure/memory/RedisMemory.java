package com.openmanus.infrastructure.memory;

import com.openmanus.domain.memory.Memory;
import com.openmanus.domain.memory.Message;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Redis 记忆实现 - 使用 Redis 持久化对话历史
 */
@Slf4j
@Component
@Getter
@Setter
public class RedisMemory implements Memory {

    @Autowired
    private ConversationService conversationService;

    @Value("${openmanus.memory.max-messages:100}")
    private int maxMessages;

    private String conversationId;
    private String userId;
    private List<Message> localCache;
    private boolean cacheDirty = false;

    public RedisMemory() {
        this.localCache = new ArrayList<>();
        this.userId = "default";
    }

    public RedisMemory(String userId) {
        this.userId = userId != null ? userId : "default";
        this.localCache = new ArrayList<>();
        initializeConversationId();
    }

    private void initializeConversationId() {
        if (conversationService != null) {
            this.conversationId = conversationService.getOrCreateConversationId(userId);
            loadFromRedis();
        }
    }

    private void loadFromRedis() {
        if (conversationService != null && conversationId != null) {
            List<Message> messages = conversationService.getConversationHistory(conversationId);
            this.localCache = new ArrayList<>(messages);
            this.cacheDirty = false;
        }
    }

    private void saveToRedis() {
        if (conversationService != null && conversationId != null && cacheDirty) {
            conversationService.updateConversationHistory(conversationId, localCache, maxMessages);
            this.cacheDirty = false;
        }
    }

    @Override
    public void addMessage(Message message) {
        if (message == null) return;

        if (conversationId == null && conversationService != null) {
            initializeConversationId();
        }

        localCache.add(message);
        if (localCache.size() > maxMessages) {
            localCache = new ArrayList<>(localCache.subList(
                    localCache.size() - maxMessages,
                    localCache.size()
            ));
        }

        cacheDirty = true;
        saveToRedis();
    }


    @Override
    public void addMessages(List<Message> messages) {
        if (messages == null || messages.isEmpty()) {
            return;
        }

        localCache.addAll(messages);

        if (localCache.size() > maxMessages) {
            localCache = new ArrayList<>(localCache.subList(
                    localCache.size() - maxMessages,
                    localCache.size()
            ));
        }

        cacheDirty = true;
        saveToRedis();
    }

    @Override
    public List<Message> getMessages() {
        return new ArrayList<>(localCache);
    }

    @Override
    public void clear() {
        localCache.clear();
        cacheDirty = true;
        saveToRedis();
    }

    @Override
    public List<Message> getRecentMessages(int n) {
        int size = localCache.size();
        int fromIndex = Math.max(0, size - n);
        return new ArrayList<>(localCache.subList(fromIndex, size));
    }

}