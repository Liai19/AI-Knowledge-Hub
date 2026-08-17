package com.fitai.ai.llm;

import java.util.List;

public record LlmChatResult(String content, List<LlmToolCall> toolCalls,
                            Integer promptTokens, Integer completionTokens, Integer totalTokens) {

    public LlmChatResult(String content, Integer promptTokens, Integer completionTokens, Integer totalTokens) {
        this(content, null, promptTokens, completionTokens, totalTokens);
    }
}
