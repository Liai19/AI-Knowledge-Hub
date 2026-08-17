package com.fitai.ai.agent;

/**
 * Agent 单步执行记录（仅展示 Tool 与结果摘要，不包含模型隐藏推理）。
 */
public record AgentStep(int step, String toolName, String arguments,
                        boolean success, String result, String summary) {
}
