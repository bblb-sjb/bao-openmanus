package com.openmanus.domain.llm;

import com.openmanus.domain.memory.Message;
import lombok.ToString;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * LLM 服务接口 - 对应 Python 版本的 app/llm.py LLM
 *
 * 封装与大语言模型的交互，支持普通对话和工具调用
 */
public interface LLMService {

    /**
     * 普通对话 - 对应 Python: LLM.ask()
     *
     * @param messages 对话消息列表
     * @param systemMessages 可选的系统消息
     * @param stream 是否流式返回（暂不支持，保留接口）
     * @param temperature 采样温度
     * @return LLM 响应内容
     */
    CompletableFuture<String> ask(
            List<Message> messages,
            List<Message> systemMessages,
            boolean stream,
            Double temperature
    );

    /**
     * 工具调用 - 对应 Python: LLM.ask_tool()
     *
     * @param messages 对话消息列表
     * @param systemMessages 可选的系统消息
     * @param tools 可用工具列表（函数调用格式）
     * @param toolChoice 工具选择策略（auto, required, none）
     * @param temperature 采样温度
     * @return LLM 响应（包含工具调用信息）
     */
    CompletableFuture<LLMResponse> askWithTools(
            List<Message> messages,
            List<Message> systemMessages,
            List<Map<String, Object>> tools,
            String toolChoice,
            Double temperature
    );

    /**
     * 带图片的对话 - 对应 Python: LLM.ask_with_images()
     */
    CompletableFuture<String> askWithImages(
            List<Message> messages,
            List<String> imageUrls,
            List<Message> systemMessages,
            boolean stream,
            Double temperature
    );

    /**
     * LLM 响应模型 - 对应 Python: ChatCompletionMessage
     */
    @ToString
    class LLMResponse {
        private String content;
        private List<Message.ToolCall> toolCalls;

        public LLMResponse(String content, List<Message.ToolCall> toolCalls) {
            this.content = content;
            this.toolCalls = toolCalls;
        }

        public String getContent() {
            return content;
        }

        public List<Message.ToolCall> getToolCalls() {
            return toolCalls;
        }

        public boolean hasToolCalls() {
            return toolCalls != null && !toolCalls.isEmpty();
        }
    }
}