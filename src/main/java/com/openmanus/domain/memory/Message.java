package com.openmanus.domain.memory;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

/**
 * 消息模型
 *
 * 表示对话中的一条消息，支持多种角色和内容类型
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class Message {

    /**
     * 消息角色
     */
    public enum Role {
        SYSTEM("system"),
        USER("user"),
        ASSISTANT("assistant"),
        TOOL("tool");

        private final String value;

        Role(String value) {
            this.value = value;
        }

        @JsonValue
        public String getValue() {
            return value;
        }
    }

    private Role role;
    private String content;
    private List<ToolCall> toolCalls;
    private String name;  // 用于 tool 消息
    private String toolCallId;  // 用于 tool 消息
    private String base64Image;  // 支持多模态

    /**
     * 工具调用模型 - 对应 Python: ToolCall
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ToolCall {
        private String id;
        private String type;  // 通常是 "function"
        private Function function;

        @Data
        @Builder
        @NoArgsConstructor
        @AllArgsConstructor
        public static class Function {
            private String name;
            private String arguments;  // JSON 字符串
        }
    }

    /**
     * 创建用户消息 - 对应 Python: Message.user_message()
     */
    public static Message userMessage(String content, String base64Image) {
        return Message.builder()
                .role(Role.USER)
                .content(content)
                .base64Image(base64Image)
                .build();
    }

    public static Message userMessage(String content) {
        return userMessage(content, null);
    }

    /**
     * 创建系统消息 - 对应 Python: Message.system_message()
     */
    public static Message systemMessage(String content) {
        return Message.builder()
                .role(Role.SYSTEM)
                .content(content)
                .build();
    }

    /**
     * 创建助手消息 - 对应 Python: Message.assistant_message()
     */
    public static Message assistantMessage(String content, String base64Image) {
        return Message.builder()
                .role(Role.ASSISTANT)
                .content(content)
                .base64Image(base64Image)
                .build();
    }

    public static Message assistantMessage(String content) {
        return assistantMessage(content, null);
    }

    /**
     * 从工具调用创建消息 - 对应 Python: Message.from_tool_calls()
     */
    public static Message fromToolCalls(String content, List<ToolCall> toolCalls) {
        return Message.builder()
                .role(Role.ASSISTANT)
                .content(content)
                .toolCalls(toolCalls)
                .build();
    }

    /**
     * 创建工具消息 - 对应 Python: Message.tool_message()
     */
    public static Message toolMessage(String content, String name, String toolCallId, String base64Image) {
        return Message.builder()
                .role(Role.TOOL)
                .content(content)
                .name(name)
                .toolCallId(toolCallId)
                .base64Image(base64Image)
                .build();
    }

    public static Message toolMessage(String content, String name, String toolCallId) {
        return toolMessage(content, name, toolCallId, null);
    }

    /**
     * 转换为 Map（用于 LLM API 调用）- 对应 Python: Message.to_dict()
     */
    public Map<String, Object> toMap() {
        // 基础实现，完整实现将在 LLMService 中处理
        return Map.of(
                "role", role.getValue(),
                "content", content != null ? content : ""
        );
    }
}