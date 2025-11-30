package com.openmanus.domain.memory;

import java.util.List;

/**
 * 记忆接口 - 对应 Python 版本的 app/schema.py Memory
 *
 * 管理 Agent 的对话历史和上下文
 */
public interface Memory {

    /**
     * 添加消息到记忆 - 对应 Python: Memory.add_message()
     */
    void addMessage(Message message);

    /**
     * 批量添加消息 - 对应 Python: Memory.add_messages()
     */
    void addMessages(List<Message> messages);

    /**
     * 获取所有消息 - 对应 Python: Memory.messages
     */
    List<Message> getMessages();

    /**
     * 清空记忆 - 对应 Python: Memory.clear()
     */
    void clear();

    /**
     * 获取最近的 N 条消息 - 对应 Python: Memory.get_recent_messages()
     */
    List<Message> getRecentMessages(int n);

    /**
     * 获取最大消息数量限制
     */
    int getMaxMessages();

    /**
     * 设置最大消息数量限制
     */
    void setMaxMessages(int maxMessages);
}