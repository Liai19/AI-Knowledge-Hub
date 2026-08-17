package com.fitai.ai.llm;

public record LlmChatResult(String content, Integer promptTokens, Integer completionTokens, Integer totalTokens) {
}
