package com.openmanus.domain.tool;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * ToolResult 测试类
 */
class ToolResultTest {

    /**
     * 测试成功结果
     */
    @Test
    void testSuccessResult() {
        ToolResult result = ToolResult.success("Test output");

        assertTrue(result.isValid());
        assertEquals("Test output", result.getOutput());
        assertNull(result.getError());
    }

    /**
     * 测试失败结果
     */
    @Test
    void testFailureResult() {
        ToolResult result = ToolResult.failure("Test error");

        // isValid() 表示"是否成功"，失败结果应该是无效的
        assertFalse(result.isValid());
        assertNull(result.getOutput());
        assertEquals("Test error", result.getError());
    }

    /**
     * 测试 toString 方法
     */
    @Test
    void testToString() {
        ToolResult success = ToolResult.success("Output");
        assertEquals("Output", success.toString());

        ToolResult failure = ToolResult.failure("Error");
        assertEquals("Error: Error", failure.toString());
    }
}