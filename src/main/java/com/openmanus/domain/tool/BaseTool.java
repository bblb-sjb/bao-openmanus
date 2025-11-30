package com.openmanus.domain.tool;

import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * 工具基类 - 对应 Python 版本的 app/tool/base.py BaseTool
 *
 * 提供工具的基础实现，子类只需实现 execute 方法
 */
public abstract class BaseTool implements Tool {

    protected final String name;
    protected final String description;
    protected final Map<String, Object> parameters;

    protected BaseTool(String name, String description, Map<String, Object> parameters) {
        this.name = name;
        this.description = description;
        this.parameters = parameters != null ? parameters : Map.of();
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public String getDescription() {
        return description;
    }

    @Override
    public Map<String, Object> getParameters() {
        return parameters;
    }

    /**
     * 子类必须实现此方法 - 对应 Python: BaseTool.execute()
     */
    @Override
    public abstract CompletableFuture<ToolResult> execute(Map<String, Object> params);

    /**
     * 创建成功响应 - 对应 Python: BaseTool.success_response()
     */
    protected ToolResult successResponse(Object data) {
        return ToolResult.success(data);
    }

    /**
     * 创建失败响应 - 对应 Python: BaseTool.fail_response()
     */
    protected ToolResult failResponse(String message) {
        return ToolResult.failure(message);
    }
}