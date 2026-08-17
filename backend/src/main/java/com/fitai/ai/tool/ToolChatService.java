package com.fitai.ai.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitai.ai.llm.ChatMessage;
import com.fitai.ai.llm.LlmChatResult;
import com.fitai.ai.llm.LlmService;
import com.fitai.ai.llm.LlmToolCall;
import com.fitai.ai.prompt.PromptService;
import com.fitai.cache.CacheService;
import com.fitai.config.LlmProperties;
import com.fitai.config.RagProperties;
import com.fitai.dto.ChatRequest;
import com.fitai.entity.AiCallLog;
import com.fitai.entity.Conversation;
import com.fitai.entity.ConversationMessage;
import com.fitai.exception.BusinessException;
import com.fitai.mapper.AiCallLogMapper;
import com.fitai.mapper.ConversationMapper;
import com.fitai.mapper.ConversationMessageMapper;
import com.fitai.mapper.KnowledgeBaseMapper;
import com.fitai.security.SecurityUtils;
import com.fitai.service.AiLogService;
import com.fitai.vo.ChatResponse;
import com.fitai.vo.CitationVO;
import com.fitai.vo.MessageVO;
import com.fitai.vo.ToolCallDisplayVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Tool Calling 编排：messages + tools → DeepSeek → tool_calls → ToolRegistry 执行 →
 * tool 结果回传 → DeepSeek 最终答案。支持一次返回多个 Tool Call；最多 3 轮，避免无限循环。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ToolChatService {

    private static final int MAX_TOOL_ROUNDS = 3;

    private final ConversationMapper conversationMapper;
    private final ConversationMessageMapper messageMapper;
    private final AiCallLogMapper aiCallLogMapper;
    private final AiLogService aiLogService;
    private final KnowledgeBaseMapper knowledgeBaseMapper;
    private final LlmService llmService;
    private final PromptService promptService;
    private final ToolRegistry toolRegistry;
    private final RagProperties ragProperties;
    private final LlmProperties llmProperties;
    private final ObjectMapper objectMapper;
    private final CacheService cacheService;

    @Transactional
    public ChatResponse toolChat(ChatRequest request) {
        Long userId = SecurityUtils.requireCurrentUserId();
        String question = request.getMessage().trim();
        Conversation conversation = resolveConversation(request, userId, question);
        List<ConversationMessage> history = messageMapper.findRecent(
                conversation.getId(), ragProperties.getConversationHistorySize());
        messageMapper.insert(newMessage(conversation.getId(), "USER", question, null));
        cacheService.evictConversationMessages(conversation.getId());

        List<ChatMessage> llmMessages = new ArrayList<>();
        llmMessages.add(new ChatMessage("system", toolSystemPrompt(userId, request.getKnowledgeBaseId())));
        llmMessages.addAll(toLlmHistory(history));
        llmMessages.add(new ChatMessage("user", question));

        int toolCallsTotal = 0;
        List<CitationVO> citations = new ArrayList<>();
        List<ToolCallDisplayVO> displayCalls = new ArrayList<>();
        long start = System.currentTimeMillis();
        LlmChatResult result = null;

        try {
            for (int round = 0; round < MAX_TOOL_ROUNDS; round++) {
                result = llmService.chatWithTools(llmMessages, toolRegistry.definitions());
                if (result.toolCalls() == null || result.toolCalls().isEmpty()) {
                    break;
                }
                String assistantText = result.content() == null ? "" : result.content();
                llmMessages.add(new ChatMessage("assistant", assistantText, result.toolCalls(), null));
                saveAssistantWithToolCalls(conversation.getId(), assistantText, result.toolCalls());

                for (LlmToolCall toolCall : result.toolCalls()) {
                    toolCallsTotal++;
                    ToolResult toolResult = toolRegistry.execute(toolCall.name(), toolCall.arguments(), userId);
                    String toolContent = toolResult.success()
                            ? toolResult.resultJson()
                            : "{\"error\": \"" + escapeJson(toolResult.errorMessage()) + "\"}";
                    llmMessages.add(new ChatMessage("tool", toolContent, null, toolCall.id()));
                    saveToolMessage(conversation.getId(), toolCall.name(), toolCall.arguments(), toolResult);
                    displayCalls.add(new ToolCallDisplayVO(toolCall.name(), toolCall.arguments()));
                    if ("search_knowledge_base".equals(toolCall.name()) && toolResult.success()) {
                        citations.addAll(parseSearchCitations(toolResult.resultJson()));
                    }
                }
            }
            if (result == null || (result.toolCalls() != null && !result.toolCalls().isEmpty())) {
                throw new BusinessException(50211, "AI 工具调用轮数超限，请重新提问");
            }

            long latency = System.currentTimeMillis() - start;
            String finalAnswer = result.content() == null ? "" : result.content();
            saveAssistantMessage(conversation.getId(), finalAnswer, citations);
            aiCallLogMapper.insert(newLog(userId, conversation.getId(), "TOOL_CHAT", toolCallsTotal,
                    llmProperties.getModel(), result.promptTokens(), result.completionTokens(),
                    result.totalTokens(), latency, 1, null, null));
            return ChatResponse.builder()
                    .conversationId(conversation.getId())
                    .message(new MessageVO("ASSISTANT", finalAnswer))
                    .citations(citations)
                    .toolCalls(displayCalls)
                    .build();
        } catch (BusinessException e) {
            long latency = System.currentTimeMillis() - start;
            log.error("Tool Chat 失败: conversationId={}, code={}, error={}",
                    conversation.getId(), e.getCode(), e.getMessage());
            AiCallLog failLog = newLog(userId, conversation.getId(), "TOOL_CHAT", toolCallsTotal,
                    llmProperties.getModel(), null, null, null, latency, 0,
                    String.valueOf(e.getCode()), truncate(e.getMessage(), 1000));
            failLog.setConversationId(null);
            aiLogService.record(failLog);
            throw new BusinessException(50210, "AI 服务暂时不可用，请稍后重试。");
        } catch (Exception e) {
            long latency = System.currentTimeMillis() - start;
            log.error("Tool Chat 异常: conversationId={}, error={}", conversation.getId(), e.getMessage(), e);
            AiCallLog failLog = newLog(userId, conversation.getId(), "TOOL_CHAT", toolCallsTotal,
                    llmProperties.getModel(), null, null, null, latency, 0, "50000",
                    truncate(e.getMessage(), 1000));
            failLog.setConversationId(null);
            aiLogService.record(failLog);
            throw new BusinessException(50210, "AI 服务暂时不可用，请稍后重试。");
        }
    }

    private String toolSystemPrompt(Long userId, Long selectedKnowledgeBaseId) {
        List<com.fitai.vo.KnowledgeBaseVO> knowledgeBases =
                knowledgeBaseMapper.findVOByOwnerId(userId);
        String kbList = knowledgeBases.isEmpty()
                ? "（无）"
                : knowledgeBases.stream()
                        .map(kb -> "id=" + kb.getId() + " 名称=" + kb.getName())
                        .collect(Collectors.joining("；"));
        String hint = selectedKnowledgeBaseId == null
                ? ""
                : "\n用户当前选中的知识库 id=" + selectedKnowledgeBaseId + "。";
        return promptService.systemPrompt()
                + "\n\n当前用户可用的知识库列表：" + kbList + hint
                + "\n需要调用 search_knowledge_base 或 get_knowledge_base_stats 时，"
                + "必须使用列表中真实存在的 knowledgeBaseId。";
    }

    private Conversation resolveConversation(ChatRequest request, Long userId, String question) {
        if (request.getConversationId() != null) {
            Conversation conversation = conversationMapper.findById(request.getConversationId());
            if (conversation == null) {
                throw new BusinessException(40402, "会话不存在");
            }
            if (!conversation.getUserId().equals(userId)) {
                throw new BusinessException(40303, "无权访问该会话");
            }
            return conversation;
        }
        Conversation conversation = new Conversation();
        conversation.setUserId(userId);
        conversation.setTitle(truncate(question, 30));
        conversation.setKnowledgeBaseId(request.getKnowledgeBaseId());
        conversationMapper.insert(conversation);
        return conversation;
    }

    private List<ChatMessage> toLlmHistory(List<ConversationMessage> history) {
        List<ChatMessage> result = new ArrayList<>();
        for (ConversationMessage message : history) {
            String role = switch (message.getRole()) {
                case "USER" -> "user";
                case "ASSISTANT" -> "assistant";
                default -> null;
            };
            if (role != null && message.getContent() != null && !message.getContent().isBlank()) {
                result.add(new ChatMessage(role, truncate(message.getContent(), ragProperties.getMaxMessageChars())));
            }
        }
        return result;
    }

    private ConversationMessage newMessage(Long conversationId, String role, String content, String metadata) {
        ConversationMessage message = new ConversationMessage();
        message.setConversationId(conversationId);
        message.setRole(role);
        message.setContent(content);
        message.setMetadata(metadata);
        return message;
    }

    private void saveAssistantWithToolCalls(Long conversationId, String content, List<LlmToolCall> toolCalls) {
        try {
            List<Map<String, Object>> calls = toolCalls.stream()
                    .map(call -> {
                        Map<String, Object> item = new LinkedHashMap<>();
                        item.put("name", call.name());
                        item.put("arguments", call.arguments());
                        return item;
                    })
                    .toList();
            String metadata = objectMapper.writeValueAsString(Map.of("toolCalls", calls));
            messageMapper.insert(newMessage(conversationId, "ASSISTANT", content, metadata));
            cacheService.evictConversationMessages(conversationId);
        } catch (Exception e) {
            log.warn("保存 Tool Call 助手消息失败: {}", e.getMessage());
        }
    }

    private void saveToolMessage(Long conversationId, String toolName, String arguments, ToolResult toolResult) {
        try {
            Map<String, Object> metadata = new LinkedHashMap<>();
            metadata.put("toolName", toolName);
            metadata.put("arguments", arguments);
            metadata.put("success", toolResult.success());
            metadata.put("result", toolResult.success()
                    ? objectMapper.readTree(toolResult.resultJson())
                    : toolResult.errorMessage());
            String metadataJson = objectMapper.writeValueAsString(metadata);
            String content = toolResult.success()
                    ? toolResult.resultJson()
                    : "{\"error\": \"" + escapeJson(toolResult.errorMessage()) + "\"}";
            messageMapper.insert(newMessage(conversationId, "TOOL", content, metadataJson));
            cacheService.evictConversationMessages(conversationId);
        } catch (Exception e) {
            log.warn("保存 Tool 消息失败: {}", e.getMessage());
        }
    }

    private void saveAssistantMessage(Long conversationId, String content, List<CitationVO> citations) {
        String metadata = null;
        try {
            metadata = objectMapper.writeValueAsString(citations);
        } catch (Exception e) {
            log.warn("序列化引用信息失败: {}", e.getMessage());
        }
        messageMapper.insert(newMessage(conversationId, "ASSISTANT", content, metadata));
        cacheService.evictConversationMessages(conversationId);
    }

    private List<CitationVO> parseSearchCitations(String resultJson) {
        List<CitationVO> citations = new ArrayList<>();
        try {
            JsonNode node = objectMapper.readTree(resultJson);
            for (JsonNode item : node.path("results")) {
                citations.add(CitationVO.builder()
                        .documentId(item.path("documentId").isNull() ? null : item.path("documentId").asLong())
                        .documentName(item.path("documentName").asText(null))
                        .pageNumber(item.path("pageNumber").isNull() ? null : item.path("pageNumber").asInt())
                        .chunkId(item.path("chunkId").asText(null))
                        .chunkIndex(item.path("chunkIndex").isNull() ? null : item.path("chunkIndex").asInt())
                        .score(item.path("score").isNull() ? null : item.path("score").asDouble())
                        .build());
            }
        } catch (Exception e) {
            log.warn("解析检索引用失败: {}", e.getMessage());
        }
        return citations;
    }

    private AiCallLog newLog(Long userId, Long conversationId, String requestType, Integer toolCount,
                             String model, Integer promptTokens, Integer completionTokens, Integer totalTokens,
                             Long latencyMs, int success, String errorCode, String errorMessage) {
        AiCallLog logEntry = new AiCallLog();
        logEntry.setUserId(userId);
        logEntry.setConversationId(conversationId);
        logEntry.setRequestType(requestType);
        logEntry.setToolCount(toolCount);
        logEntry.setModel(model);
        logEntry.setPromptTokens(promptTokens);
        logEntry.setCompletionTokens(completionTokens);
        logEntry.setTotalTokens(totalTokens);
        logEntry.setLatencyMs(latencyMs);
        logEntry.setSuccess(success);
        logEntry.setErrorCode(errorCode);
        logEntry.setErrorMessage(errorMessage);
        return logEntry;
    }

    private String escapeJson(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private String truncate(String message, int max) {
        if (message == null) {
            return null;
        }
        return message.length() <= max ? message : message.substring(0, max);
    }
}
