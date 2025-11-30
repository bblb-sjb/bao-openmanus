package com.openmanus.domain.tool;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tool 接口测试类
 */
class ToolTest {

    /**
     * 测试工具实现
     */
    static class TestTool extends BaseTool {
        public TestTool() {
            super(
                    "test_tool",
                    "A test tool",
                    Map.of(
                            "type", "object",
                            "properties", Map.of(
                                    "input", Map.of(
                                            "type", "string",
                                            "description", "Input parameter"
                                    )
                            )
                    )
            );
        }

        @Override
        public CompletableFuture<ToolResult> execute(Map<String, Object> params) {
            String input = (String) params.getOrDefault("input", "");
            return CompletableFuture.completedFuture(
                    ToolResult.success("Processed: " + input)
            );
        }
    }

    /**
     * 测试工具执行
     */
    @Test
    void testToolExecution() {
        Tool tool = new TestTool();
        Map<String, Object> params = Map.of("input", "test");

        CompletableFuture<ToolResult> future = tool.execute(params);
        ToolResult result = future.join();

        assertTrue(result.isValid());
        assertEquals("Processed: test", result.getOutput().toString());
    }

    /**
     * 测试工具函数调用格式
     */
    @Test
    void testToolToFunctionCallFormat() {
        Tool tool = new TestTool();
        Map<String, Object> format = tool.toFunctionCallFormat();

        assertEquals("function", format.get("type"));
        assertTrue(format.containsKey("function"));

        @SuppressWarnings("unchecked")
        Map<String, Object> function = (Map<String, Object>) format.get("function");
        assertEquals("test_tool", function.get("name"));
        assertEquals("A test tool", function.get("description"));
    }
}