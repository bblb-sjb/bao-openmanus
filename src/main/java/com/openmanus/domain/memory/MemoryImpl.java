package com.openmanus.domain.memory;

import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

/**
 * 记忆实现
 *
 * 使用列表存储消息，支持最大消息数限制
 */
@Getter
@Setter
public class MemoryImpl implements Memory {

    private List<Message> messages;
    private int maxMessages;

    public MemoryImpl() {
        this.messages = new ArrayList<>();
        this.maxMessages = 100;
    }

    public MemoryImpl(int maxMessages) {
        this.messages = new ArrayList<>();
        this.maxMessages = maxMessages;
    }

    @Override
    public void addMessage(Message message) {
        if (message == null) {
            return;
        }
        messages.add(message);
        // 如果超过限制，保留最近的 N 条消息
        // 对应 Python: self.messages = self.messages[-self.max_messages:]
        if (messages.size() > maxMessages) {
            messages = new ArrayList<>(messages.subList(
                    messages.size() - maxMessages,
                    messages.size()
            ));
        }
    }

    @Override
    public void addMessages(List<Message> messages) {
        if (messages == null || messages.isEmpty()) {
            return;
        }
        this.messages.addAll(messages);
        // 如果超过限制，保留最近的 N 条消息
        if (this.messages.size() > maxMessages) {
            this.messages = new ArrayList<>(this.messages.subList(
                    this.messages.size() - maxMessages,
                    this.messages.size()
            ));
        }
    }

    @Override
    public List<Message> getMessages() {
        // 返回副本，防止外部修改内部状态
        return new ArrayList<>(messages);
    }

    @Override
    public void clear() {
        messages.clear();
    }

    @Override
    public List<Message> getRecentMessages(int n) {
        if (n <= 0 || messages.isEmpty()) {
            return new ArrayList<>();
        }
        int start = Math.max(0, messages.size() - n);
        return new ArrayList<>(messages.subList(start, messages.size()));
    }

    @Override
    public int getMaxMessages() {
        return maxMessages;
    }

    @Override
    public void setMaxMessages(int maxMessages) {
        if (maxMessages <= 0) {
            throw new IllegalArgumentException("maxMessages must be greater than zero");
        }
        this.maxMessages = maxMessages;
        trimToMaxSize();
    }

    private void trimToMaxSize() {
        if (messages.size() > maxMessages) {
            messages = new ArrayList<>(messages.subList(
                    messages.size() - maxMessages,
                    messages.size()
            ));
        }
    }
}