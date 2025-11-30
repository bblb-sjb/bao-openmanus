package com.openmanus.domain.tool;

import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * 工具接口 - 对应 Python 版本的 app/tool/base.py BaseTool
 *
 * 所有工具必须实现此接口，提供名称、描述和执行方法
 */
public interface Tool {

    /**
     * 获取工具名称 - 对应 Python: BaseTool.name
     */
    String getName();

    /**
     * 获取工具描述 - 对应 Python: BaseTool.description
     */
    String getDescription();

    /**
     * 获取工具参数 Schema（JSON Schema 格式）- 对应 Python: BaseTool.parameters
     */
    Map<String, Object> getParameters();

    /**
     * 执行工具 - 对应 Python: BaseTool.execute()
     *
     * @param params 工具参数（从 LLM 的 function call arguments 解析而来）
     * @return 工具执行结果
     */
    CompletableFuture<ToolResult> execute(Map<String, Object> params);

    /**
     * 转换为函数调用格式（用于 LLM）- 对应 Python: BaseTool.to_param()
     */
    default Map<String, Object> toFunctionCallFormat() {
        return Map.of(
                "type", "function",
                "function", Map.of(
                        "name", getName(),
                        "description", getDescription(),
                        "parameters", getParameters()
                )
        );
    }

    /**
     * 清理资源（如果工具需要）- 对应 Python: BaseTool.cleanup()
     */
    default CompletableFuture<Void> cleanup() {
        return CompletableFuture.completedFuture(null);
    }
}