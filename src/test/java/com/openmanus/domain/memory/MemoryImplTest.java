package com.openmanus.domain.memory;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * MemoryImpl 测试类
 *
 * 对应功能：app/schema.py Memory
 */
class MemoryImplTest {

    private Memory memory;

    @BeforeEach
    void setUp() {
        memory = new MemoryImpl();
    }

    @Test
    void testAddMessage() {
        // 测试添加单条消息
        Message msg = Message.userMessage("Hello");
        memory.addMessage(msg);

        List<Message> messages = memory.getMessages();
        assertEquals(1, messages.size());
        assertEquals("Hello", messages.get(0).getContent());
    }

    @Test
    void testAddNullMessage() {
        // 测试添加 null 消息（应该被忽略）
        memory.addMessage(null);
        assertEquals(0, memory.getMessages().size());
    }

    @Test
    void testAddMessages() {
        // 测试批量添加消息
        List<Message> messages = List.of(
                Message.userMessage("Hello"),
                Message.assistantMessage("Hi there"),
                Message.userMessage("How are you?")
        );
        memory.addMessages(messages);

        assertEquals(3, memory.getMessages().size());
    }

    @Test
    void testAddEmptyMessages() {
        // 测试添加空列表（应该被忽略）
        memory.addMessages(List.of());
        assertEquals(0, memory.getMessages().size());

        memory.addMessages(null);
        assertEquals(0, memory.getMessages().size());
    }

    @Test
    void testMemoryMaxLimit() {
        // 测试最大消息数限制
        Memory limitedMemory = new MemoryImpl(3);

        // 添加 5 条消息
        for (int i = 0; i < 5; i++) {
            limitedMemory.addMessage(Message.userMessage("Msg " + i));
        }

        // 应该只保留最后 3 条
        List<Message> messages = limitedMemory.getMessages();
        assertEquals(3, messages.size());
        assertEquals("Msg 2", messages.get(0).getContent());
        assertEquals("Msg 3", messages.get(1).getContent());
        assertEquals("Msg 4", messages.get(2).getContent());
    }

    @Test
    void testMemoryMaxLimitWithBatchAdd() {
        // 测试批量添加时的最大消息数限制
        Memory limitedMemory = new MemoryImpl(3);

        List<Message> messages = List.of(
                Message.userMessage("Msg 0"),
                Message.userMessage("Msg 1"),
                Message.userMessage("Msg 2"),
                Message.userMessage("Msg 3"),
                Message.userMessage("Msg 4")
        );
        limitedMemory.addMessages(messages);

        // 应该只保留最后 3 条
        List<Message> result = limitedMemory.getMessages();
        assertEquals(3, result.size());
        assertEquals("Msg 2", result.get(0).getContent());
        assertEquals("Msg 3", result.get(1).getContent());
        assertEquals("Msg 4", result.get(2).getContent());
    }

    @Test
    void testClear() {
        // 测试清空记忆
        memory.addMessage(Message.userMessage("Hello"));
        memory.addMessage(Message.assistantMessage("Hi"));

        memory.clear();

        assertEquals(0, memory.getMessages().size());
    }

    @Test
    void testGetRecentMessages() {
        // 测试获取最近 N 条消息
        for (int i = 0; i < 10; i++) {
            memory.addMessage(Message.userMessage("Msg " + i));
        }

        List<Message> recent = memory.getRecentMessages(3);
        assertEquals(3, recent.size());
        assertEquals("Msg 7", recent.get(0).getContent());
        assertEquals("Msg 8", recent.get(1).getContent());
        assertEquals("Msg 9", recent.get(2).getContent());
    }

    @Test
    void testGetRecentMessagesWithLessThanN() {
        // 测试消息数少于 N 的情况
        memory.addMessage(Message.userMessage("Msg 0"));
        memory.addMessage(Message.userMessage("Msg 1"));

        List<Message> recent = memory.getRecentMessages(5);
        assertEquals(2, recent.size());
    }

    @Test
    void testGetRecentMessagesWithZero() {
        // 测试 N=0 的情况
        memory.addMessage(Message.userMessage("Hello"));

        List<Message> recent = memory.getRecentMessages(0);
        assertEquals(0, recent.size());
    }

    @Test
    void testGetRecentMessagesWithEmptyMemory() {
        // 测试空记忆的情况
        List<Message> recent = memory.getRecentMessages(5);
        assertEquals(0, recent.size());
    }

    @Test
    void testGetMessagesReturnsCopy() {
        // 测试 getMessages() 返回副本，外部修改不影响内部
        memory.addMessage(Message.userMessage("Hello"));

        List<Message> messages = memory.getMessages();
        messages.add(Message.userMessage("New message"));  // 尝试修改

        // 内部应该不受影响
        assertEquals(1, memory.getMessages().size());
    }

    @Test
    void testDefaultMaxMessages() {
        // 测试默认最大消息数
        Memory defaultMemory = new MemoryImpl();
        assertEquals(100, defaultMemory.getMaxMessages());
    }

    @Test
    void testSetMaxMessages() {
        // 测试设置最大消息数
        memory.setMaxMessages(50);
        assertEquals(50, memory.getMaxMessages());

        // 添加超过限制的消息
        for (int i = 0; i < 60; i++) {
            memory.addMessage(Message.userMessage("Msg " + i));
        }

        assertEquals(50, memory.getMessages().size());
    }

    @Test
    void testMemoryPreservesOrder() {
        // 测试消息顺序保持不变
        memory.addMessage(Message.userMessage("First"));
        memory.addMessage(Message.assistantMessage("Second"));
        memory.addMessage(Message.userMessage("Third"));

        List<Message> messages = memory.getMessages();
        assertEquals("First", messages.get(0).getContent());
        assertEquals("Second", messages.get(1).getContent());
        assertEquals("Third", messages.get(2).getContent());
    }
}