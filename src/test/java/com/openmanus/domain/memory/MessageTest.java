package com.openmanus.domain.memory;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Message 测试类
 *
 * 对应功能：app/schema.py Message
 */
class MessageTest {

    @Test
    void testMessageCreation() {
        // 测试用户消息创建
        Message msg = Message.userMessage("Hello");
        assertEquals(Message.Role.USER, msg.getRole());
        assertEquals("Hello", msg.getContent());
        assertNull(msg.getBase64Image());
    }

    @Test
    void testUserMessageWithImage() {
        // 测试带图片的用户消息
        Message msg = Message.userMessage("Look at this", "base64image123");
        assertEquals(Message.Role.USER, msg.getRole());
        assertEquals("Look at this", msg.getContent());
        assertEquals("base64image123", msg.getBase64Image());
    }

    @Test
    void testSystemMessage() {
        // 测试系统消息创建
        Message msg = Message.systemMessage("You are a helpful assistant");
        assertEquals(Message.Role.SYSTEM, msg.getRole());
        assertEquals("You are a helpful assistant", msg.getContent());
    }

    @Test
    void testAssistantMessage() {
        // 测试助手消息创建
        Message msg = Message.assistantMessage("I can help you");
        assertEquals(Message.Role.ASSISTANT, msg.getRole());
        assertEquals("I can help you", msg.getContent());
    }

    @Test
    void testToolMessage() {
        // 测试工具消息创建
        Message msg = Message.toolMessage("Result", "tool_name", "call_id_123");
        assertEquals(Message.Role.TOOL, msg.getRole());
        assertEquals("Result", msg.getContent());
        assertEquals("tool_name", msg.getName());
        assertEquals("call_id_123", msg.getToolCallId());
    }

    @Test
    void testFromToolCalls() {
        // 测试从工具调用创建消息
        Message.ToolCall toolCall = Message.ToolCall.builder()
                .id("call_123")
                .type("function")
                .function(Message.ToolCall.Function.builder()
                        .name("test_tool")
                        .arguments("{\"input\": \"test\"}")
                        .build())
                .build();

        Message msg = Message.fromToolCalls("", List.of(toolCall));
        assertEquals(Message.Role.ASSISTANT, msg.getRole());
        assertNotNull(msg.getToolCalls());
        assertEquals(1, msg.getToolCalls().size());
        assertEquals("call_123", msg.getToolCalls().get(0).getId());
    }

    @Test
    void testToMap() {
        // 测试转换为 Map
        Message msg = Message.userMessage("Hello");
        Map<String, Object> map = msg.toMap();

        assertEquals("user", map.get("role"));
        assertEquals("Hello", map.get("content"));
    }

    @Test
    void testMessageSerialization() throws Exception {
        // 测试 Jackson 序列化
        ObjectMapper mapper = new ObjectMapper();
        Message msg = Message.userMessage("Hello");

        String json = mapper.writeValueAsString(msg);
        assertNotNull(json);
        assertTrue(json.contains("user"));
        assertTrue(json.contains("Hello"));

        // 测试反序列化
        Message deserialized = mapper.readValue(json, Message.class);
        assertEquals(Message.Role.USER, deserialized.getRole());
        assertEquals("Hello", deserialized.getContent());
    }

    @Test
    void testMessageWithNullFields() throws Exception {
        // 测试 null 字段序列化（应该被忽略）
        ObjectMapper mapper = new ObjectMapper();
        Message msg = Message.builder()
                .role(Message.Role.USER)
                .content("Hello")
                .base64Image(null)  // null 字段
                .build();

        String json = mapper.writeValueAsString(msg);
        // base64Image 为 null，应该被 @JsonInclude(NON_NULL) 忽略
        assertFalse(json.contains("base64Image"));
    }

    @Test
    void testRoleEnum() {
        // 测试 Role 枚举
        assertEquals("system", Message.Role.SYSTEM.getValue());
        assertEquals("user", Message.Role.USER.getValue());
        assertEquals("assistant", Message.Role.ASSISTANT.getValue());
        assertEquals("tool", Message.Role.TOOL.getValue());
    }
}