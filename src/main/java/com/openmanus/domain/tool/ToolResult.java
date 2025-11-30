package com.openmanus.domain.tool;

import lombok.Builder;
import lombok.Data;

/**
 * 工具执行结果 - 对应 Python 版本的 app/tool/base.py ToolResult
 *
 * 封装工具执行的输出、错误信息、图片等
 */
@Data
@Builder
public class ToolResult {

    private Object output;  // 工具输出结果
    private String error;   // 错误信息
    private String base64Image;  // Base64 编码的图片（用于多模态）
    private String system;  // 系统消息

    /**
     * 判断结果是否有效（成功）- 对应 Python: ToolResult.__bool__()
     * 
     * 注意：这里"有效"表示"成功"，即没有错误
     * 失败的结果（有 error）被认为是无效的
     */
    public boolean isValid() {
        // 有错误就是无效的
        if (error != null) {
            return false;
        }
        // 没有错误，且有输出（output、base64Image 或 system），就是有效的
        return output != null || base64Image != null || system != null;
    }

    /**
     * 创建成功结果 - 对应 Python: BaseTool.success_response()
     */
    public static ToolResult success(Object output) {
        return ToolResult.builder()
                .output(output)
                .build();
    }

    /**
     * 创建失败结果 - 对应 Python: BaseTool.fail_response()
     */
    public static ToolResult failure(String error) {
        return ToolResult.builder()
                .error(error)
                .build();
    }

    @Override
    public String toString() {
        if (error != null) {
            return "Error: " + error;
        }
        return output != null ? output.toString() : "";
    }
}