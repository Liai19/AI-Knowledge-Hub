package com.fitai.ai.llm;

import java.util.List;

/**
 * 发送给 LLM 的消息。toolCalls 用于回显 assistant 的 function calling；
 * toolCallId 用于 tool 角色的结果消息。
 */
public record ChatMessage(String role, String content, List<LlmToolCall> toolCalls, String toolCallId) {

    public ChatMessage(String role, String content) {
        this(role, content, null, null);
    }
}
