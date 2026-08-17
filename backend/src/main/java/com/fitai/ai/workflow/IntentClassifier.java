package com.fitai.ai.workflow;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitai.ai.llm.ChatMessage;
import com.fitai.ai.llm.LlmChatResult;
import com.fitai.ai.llm.LlmService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * 意图分类：用 DeepSeek 输出严格 JSON {intent, confidence}；
 * 解析失败或意图非法时安全回退到 RAG，不抛出服务异常。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class IntentClassifier {

    private static final Set<String> INTENTS = Set.of("RAG", "TOOL", "CHAT");
    private static final String CLASSIFY_PROMPT = """
            你是问题分类器。把用户问题分类为三种意图之一：
            RAG：需要检索知识库内容（制度、条款、文档内容）才能回答的问题；
            TOOL：需要查询知识库统计或文档信息的问题（如“有多少文档”“多少个已索引”）；
            CHAT：问候、闲聊或与知识库无关的普通问题。
            只输出严格 JSON，不要输出任何其他内容，格式：{"intent":"RAG","confidence":0.9}
            """;

    private final LlmService llmService;
    private final ObjectMapper objectMapper;

    public WorkflowDecision classify(String question) {
        try {
            LlmChatResult result = llmService.chat(java.util.List.of(
                    new ChatMessage("system", CLASSIFY_PROMPT),
                    new ChatMessage("user", question)));
            JsonNode node = extractJson(result.content());
            String intent = node.path("intent").asText("").trim().toUpperCase();
            double confidence = node.path("confidence").asDouble(0);
            if (INTENTS.contains(intent)) {
                return new WorkflowDecision(intent, confidence);
            }
            log.warn("意图分类结果非法，回退 RAG: {}", result.content());
        } catch (Exception e) {
            log.warn("意图分类失败，回退 RAG: {}", e.getMessage());
        }
        return new WorkflowDecision("RAG", 0);
    }

    private JsonNode extractJson(String content) {
        if (content == null) {
            throw new IllegalArgumentException("分类结果为空");
        }
        String trimmed = content.trim();
        try {
            return objectMapper.readTree(trimmed);
        } catch (Exception e) {
            int start = trimmed.indexOf('{');
            int end = trimmed.lastIndexOf('}');
            if (start >= 0 && end > start) {
                try {
                    return objectMapper.readTree(trimmed.substring(start, end + 1));
                } catch (Exception ex) {
                    throw new IllegalArgumentException("无法从分类结果中提取 JSON", ex);
                }
            }
            throw new IllegalArgumentException("无法从分类结果中提取 JSON: " + trimmed);
        }
    }
}
