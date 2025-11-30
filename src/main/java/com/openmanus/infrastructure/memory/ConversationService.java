package com.openmanus.infrastructure.memory;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.openmanus.domain.memory.Message;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 对话服务 - 管理对话历史
 *
 * 对应 Python 版本的对话历史管理，使用 Redis 存储对话历史
 *
 * 功能：
 * - 为每个用户/会话维护对话ID
 * - 从 Redis 中读取历史消息
 * - 将最新消息追加到历史记录中
 * - 自动限制历史长度和过期时间
 */
@Slf4j
@Service
public class ConversationService {

    private static final String CONVERSATION_PREFIX = "conversation:";
    private static final String CURRENT_CONVERSATION_PREFIX = "user:current_conversation:";

    @Autowired
    private RedisTemplate<String, String> redisTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Value("${openmanus.memory.conversation-ttl-days:7}")
    private int conversationTtlDays;

    /**
     * 获取或创建对话ID
     *
     * @param userId 用户ID（可以是会话ID、用户标识等）
     * @return 对话ID
     */
    public String getOrCreateConversationId(String userId) {
        String key = CURRENT_CONVERSATION_PREFIX + userId;
        String conversationId = redisTemplate.opsForValue().get(key);

        if (conversationId == null || conversationId.isEmpty()) {
            conversationId = UUID.randomUUID().toString();
            redisTemplate.opsForValue().set(key, conversationId, Duration.ofDays((long) conversationTtlDays));
            log.debug("Created new conversation ID: {} for user: {}", conversationId, userId);
        }

        return conversationId;
    }

    /**
     * 获取对话历史
     *
     * @param conversationId 对话ID
     * @return 消息列表
     */
    public List<Message> getConversationHistory(String conversationId) {
        try {
            String key = CONVERSATION_PREFIX + conversationId;
            String historyJson = redisTemplate.opsForValue().get(key);

            if (historyJson == null || historyJson.isEmpty()) {
                return new ArrayList<>();
            }

            // 从 JSON 反序列化为 Message 列表
            List<Message> messages = objectMapper.readValue(
                    historyJson,
                    new TypeReference<List<Message>>() {}
            );

            log.debug("Retrieved {} messages from conversation: {}", messages.size(), conversationId);
            return messages;
        } catch (Exception e) {
            log.error("Failed to get conversation history for conversation: " + conversationId, e);
            return new ArrayList<>();
        }
    }

    /**
     * 更新对话历史
     *
     * @param conversationId 对话ID
     * @param messages 要添加的消息列表
     * @param maxMessages 最大消息数量限制
     */
    public void updateConversationHistory(String conversationId, List<Message> messages, int maxMessages) {
        try {
            List<Message> history = getConversationHistory(conversationId);

            // 添加新的消息
            history.addAll(messages);

            // 限制历史长度（保留最近的 N 条消息）
            if (history.size() > maxMessages) {
                history = new ArrayList<>(history.subList(
                        history.size() - maxMessages,
                        history.size()
                ));
                log.debug("Trimmed conversation history to {} messages", maxMessages);
            }

            // 保存到 Redis
            String key = CONVERSATION_PREFIX + conversationId;
            String historyJson = objectMapper.writeValueAsString(history);
            redisTemplate.opsForValue().set(key, historyJson, Duration.ofDays((long) conversationTtlDays));

            log.debug("Updated conversation history for conversation: {}, total messages: {}",
                    conversationId, history.size());
        } catch (Exception e) {
            log.error("Failed to update conversation history for conversation: " + conversationId, e);
        }
    }

    /**
     * 清空对话历史
     *
     * @param conversationId 对话ID
     */
    public void clearConversationHistory(String conversationId) {
        try {
            String key = CONVERSATION_PREFIX + conversationId;
            redisTemplate.delete(key);
            log.debug("Cleared conversation history for conversation: {}", conversationId);
        } catch (Exception e) {
            log.error("Failed to clear conversation history for conversation: " + conversationId, e);
        }
    }

    /**
     * 删除用户的当前对话ID
     *
     * @param userId 用户ID
     */
    public void clearCurrentConversation(String userId) {
        try {
            String key = CURRENT_CONVERSATION_PREFIX + userId;
            redisTemplate.delete(key);
            log.debug("Cleared current conversation for user: {}", userId);
        } catch (Exception e) {
            log.error("Failed to clear current conversation for user: " + userId, e);
        }
    }
}

