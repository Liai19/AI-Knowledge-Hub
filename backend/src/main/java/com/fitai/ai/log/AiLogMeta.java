package com.fitai.ai.log;

/**
 * AI 日志附加元数据（Agent / Workflow 场景），用于覆盖默认的 request_type 与意图信息。
 */
public record AiLogMeta(String requestType, String workflowIntent, Integer agentSteps, Integer toolCount) {
}
