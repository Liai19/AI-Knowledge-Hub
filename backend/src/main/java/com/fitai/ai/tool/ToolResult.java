package com.fitai.ai.tool;

public record ToolResult(String name, boolean success, String resultJson, String errorMessage) {

    public static ToolResult ok(String name, String resultJson) {
        return new ToolResult(name, true, resultJson, null);
    }

    public static ToolResult error(String name, String errorMessage) {
        return new ToolResult(name, false, null, errorMessage);
    }
}
