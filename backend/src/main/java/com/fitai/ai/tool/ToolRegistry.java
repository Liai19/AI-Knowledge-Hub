package com.fitai.ai.tool;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 工具注册表：统一管理 Tool 定义与执行；未知工具 / 执行异常都转换为可控错误结果。
 */
@Slf4j
@Component
public class ToolRegistry {

    private final Map<String, ToolExecutor> executors = new LinkedHashMap<>();

    public ToolRegistry(List<ToolExecutor> toolExecutors) {
        for (ToolExecutor executor : toolExecutors) {
            executors.put(executor.definition().getName(), executor);
        }
    }

    public List<ToolDefinition> definitions() {
        return executors.values().stream()
                .map(ToolExecutor::definition)
                .toList();
    }

    public ToolResult execute(String name, String argumentsJson, Long userId) {
        ToolExecutor executor = executors.get(name);
        if (executor == null) {
            log.warn("未知工具被调用: {}", name);
            return ToolResult.error(name, "未知工具: " + name);
        }
        try {
            return executor.execute(argumentsJson, userId);
        } catch (com.fitai.exception.BusinessException e) {
            log.warn("工具执行被拒绝: tool={}, error={}", name, e.getMessage());
            return ToolResult.error(name, e.getMessage());
        } catch (Exception e) {
            log.error("工具执行异常: tool={}, error={}", name, e.getMessage(), e);
            return ToolResult.error(name, "工具执行失败: " + e.getMessage());
        }
    }
}
