package com.openmanus.domain.tool.impl;

import com.openmanus.domain.tool.BaseTool;
import com.openmanus.domain.tool.ToolResult;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * 终止工具 - 用于 Agent 主动结束执行
 *
 * 对应 Python 版本的特殊工具处理
 */
public class TerminateTool extends BaseTool {

    public TerminateTool() {
        super(
                "terminate",
                "Terminate the current task execution. Use this when the task is complete or cannot be completed.",
                createParametersSchema()
        );
    }

    private static Map<String, Object> createParametersSchema() {
        Map<String, Object> schema = new HashMap<>();
        schema.put("type", "object");
        schema.put("properties", Map.of(
                "reason", Map.of(
                        "type", "string",
                        "description", "Reason for termination"
                )
        ));
        schema.put("required", List.of());
        return schema;
    }

    @Override
    public CompletableFuture<ToolResult> execute(Map<String, Object> params) {
        String reason = (String) params.getOrDefault("reason", "Task completed");
        return CompletableFuture.completedFuture(
                ToolResult.success("Terminated: " + reason)
        );
    }
}