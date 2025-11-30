package com.openmanus.domain.tool;

import com.openmanus.domain.tool.impl.TerminateTool;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * ToolCollection 测试类
 */
class ToolCollectionTest {

    private ToolCollection collection;

    @BeforeEach
    void setUp() {
        collection = new ToolCollection();
    }

    /**
     * 测试添加工具
     */
    @Test
    void testAddTool() {
        Tool tool = new TerminateTool();
        collection.addTool(tool);

        assertTrue(collection.hasTool("terminate"));
        assertEquals(tool, collection.getTool("terminate"));
    }

    /**
     * 测试工具集合查找
     */
    @Test
    void testToolCollection() {
        Tool tool = new TerminateTool();
        collection.addTool(tool);

        assertTrue(collection.hasTool("terminate"));
        Tool retrieved = collection.getTool("terminate");
        assertNotNull(retrieved);
        assertEquals("terminate", retrieved.getName());
    }

    /**
     * 测试工具集合转换为函数调用格式
     */
    @Test
    void testToolCollectionToFunctionFormats() {
        collection.addTool(new TerminateTool());

        List<Map<String, Object>> formats = collection.toFunctionCallFormats();
        assertEquals(1, formats.size());

        Map<String, Object> format = formats.get(0);
        assertEquals("function", format.get("type"));
        assertTrue(format.containsKey("function"));
    }

    /**
     * 测试执行工具
     */
    @Test
    void testToolCollectionExecute() {
        collection.addTool(new TerminateTool());

        Map<String, Object> params = Map.of("reason", "Test complete");
        ToolResult result = collection.execute("terminate", params).join();

        assertTrue(result.isValid());
        assertNotNull(result.getOutput());
    }

    /**
     * 测试执行不存在的工具
     */
    @Test
    void testToolCollectionExecuteUnknownTool() {
        ToolResult result = collection.execute("unknown_tool", Map.of()).join();

        assertFalse(result.isValid());
        assertNotNull(result.getError());
        assertTrue(result.getError().contains("Unknown tool"));
    }
}