package com.fitai.ai.tool;

/**
 * 工具执行器：定义 + 执行。参数全部来自模型，执行前必须做类型与权限校验。
 */
public interface ToolExecutor {

    ToolDefinition definition();

    ToolResult execute(String argumentsJson, Long userId);
}
