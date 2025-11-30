package com.openmanus.domain.tool;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

/**
 * 工具集合 - 对应 Python 版本的 app/tool/tool_collection.py ToolCollection
 *
 * 管理多个工具，提供查找和执行功能
 */
public class ToolCollection {

    private final Map<String, Tool> toolMap;

    public ToolCollection(Tool... tools) {
        this.toolMap = new HashMap<>();
        if (tools != null) {
            for (Tool tool : tools) {
                addTool(tool);
            }
        }
    }

    /**
     * 添加工具 - 对应 Python: ToolCollection.add_tool()
     */
    public void addTool(Tool tool) {
        if (tool != null) {
            toolMap.put(tool.getName(), tool);
        }
    }

    public void addTools(Tool... tools) {
        if (tools != null) {
            for (Tool tool : tools) {
                addTool(tool);
            }
        }
    }

    /**
     * 获取工具 - 对应 Python: ToolCollection.get_tool()
     */
    public Tool getTool(String name) {
        return toolMap.get(name);
    }

    /**
     * 检查工具是否存在
     */
    public boolean hasTool(String name) {
        return toolMap.containsKey(name);
    }

    /**
     * 获取所有工具的函数调用格式 - 对应 Python: ToolCollection.to_params()
     */
    public List<Map<String, Object>> toFunctionCallFormats() {
        return toolMap.values().stream()
                .map(Tool::toFunctionCallFormat)
                .collect(Collectors.toList());
    }

    /**
     * 执行工具 - 对应 Python: ToolCollection.execute()
     */
    public CompletableFuture<ToolResult> execute(String name, Map<String, Object> toolInput) {
        Tool tool = toolMap.get(name);
        if (tool == null) {
            return CompletableFuture.completedFuture(
                    ToolResult.failure("Unknown tool: " + name)
            );
        }
        return tool.execute(toolInput);
    }

    /**
     * 获取所有工具名称
     */
    public Set<String> getToolNames() {
        return new HashSet<>(toolMap.keySet());
    }

    /**
     * 获取工具映射（只读）
     */
    public Map<String, Tool> getToolMap() {
        return Collections.unmodifiableMap(toolMap);
    }
}