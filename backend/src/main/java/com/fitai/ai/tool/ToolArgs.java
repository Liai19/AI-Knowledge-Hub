package com.fitai.ai.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitai.exception.BusinessException;

/**
 * Tool 参数解析与校验（参数来自模型，必须校验类型与必填项）。
 */
public final class ToolArgs {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private ToolArgs() {
    }

    public static JsonNode parse(String argumentsJson) {
        try {
            return MAPPER.readTree(argumentsJson == null || argumentsJson.isBlank() ? "{}" : argumentsJson);
        } catch (Exception e) {
            throw new BusinessException(40011, "工具参数格式错误: " + e.getMessage());
        }
    }

    public static long requireLong(JsonNode args, String field) {
        JsonNode node = args.get(field);
        if (node == null || !node.isNumber()) {
            throw new BusinessException(40011, "缺少或非法的参数: " + field);
        }
        return node.asLong();
    }

    public static String requireString(JsonNode args, String field) {
        JsonNode node = args.get(field);
        if (node == null || !node.isTextual() || node.asText().isBlank()) {
            throw new BusinessException(40011, "缺少或非法的参数: " + field);
        }
        return node.asText();
    }

    public static int optionalInt(JsonNode args, String field, int defaultValue, int min, int max) {
        JsonNode node = args.get(field);
        if (node == null) {
            return defaultValue;
        }
        if (!node.isNumber()) {
            throw new BusinessException(40011, "参数类型错误: " + field);
        }
        int value = node.asInt();
        if (value < min || value > max) {
            throw new BusinessException(40011, "参数超出范围: " + field + " (" + min + "-" + max + ")");
        }
        return value;
    }
}
