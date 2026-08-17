package com.fitai.ai.rag;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitai.ai.embedding.EmbeddingService;
import com.fitai.ai.llm.ChatMessage;
import com.fitai.ai.llm.LlmChatResult;
import com.fitai.ai.llm.LlmService;
import com.fitai.ai.log.AiLogMeta;
import com.fitai.cache.CacheService;
import com.fitai.ai.prompt.PromptService;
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
import com.fitai.security.SecurityUtils;
import com.fitai.service.AiLogService;
import com.fitai.service.KnowledgeBaseService;
import com.fitai.vector.QdrantHit;
import com.fitai.vector.QdrantService;
import com.fitai.vo.ChatResponse;
import com.fitai.vo.CitationVO;
import com.fitai.vo.MessageVO;
import com.fitai.vo.VectorSearchResultVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * RAG 问答编排：
 * 权限校验 → Query Embedding → Qdrant 检索 → 阈值过滤 → Context 构造
 * → 历史拼接 → DeepSeek → 答案 + 引用（引用由后端基于检索结果生成）→ 保存消息与 AI 日志。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RagService {

    private final ConversationMapper conversationMapper;
    private final ConversationMessageMapper messageMapper;
    private final AiCallLogMapper aiCallLogMapper;
    private final AiLogService aiLogService;
    private final KnowledgeBaseService knowledgeBaseService;
    private final EmbeddingService embeddingService;
    private final QdrantService qdrantService;
    private final LlmService llmService;
    private final PromptService promptService;
    private final RagContextBuilder ragContextBuilder;
    private final CitationBuilder citationBuilder;
    private final RagProperties ragProperties;
    private final LlmProperties llmProperties;
    private final ObjectMapper objectMapper;
    private final CacheService cacheService;

    @Transactional
    public ChatResponse chat(ChatRequest request) {
        return chat(request, null);
    }

    @Transactional
    public ChatResponse chat(ChatRequest request, AiLogMeta meta) {
        Long userId = SecurityUtils.requireCurrentUserId();
        String question = request.getMessage().trim();
        boolean ragMode = !"plain".equalsIgnoreCase(request.getMode());
        String requestType = meta != null ? meta.requestType() : (ragMode ? "RAG_CHAT" : "CHAT");

        Conversation conversation = resolveConversation(request, userId, question);
        List<ConversationMessage> history = messageMapper.findRecent(
                conversation.getId(), ragProperties.getConversationHistorySize());
        messageMapper.insert(newMessage(conversation.getId(), "USER", question, null));
        cacheService.evictConversationMessages(conversation.getId());

        List<VectorSearchResultVO> hits = List.of();
        if (ragMode) {
            if (request.getKnowledgeBaseId() == null) {
                throw new BusinessException(40010, "知识库问答模式必须选择知识库");
            }
            knowledgeBaseService.requireOwned(request.getKnowledgeBaseId());
            List<Float> vector = embeddingService.embedText(question);
            qdrantService.ensureCollection();
            hits = qdrantService.search(vector, request.getKnowledgeBaseId(), ragProperties.getTopK()).stream()
                    .map(this::toSearchVO)
                    .filter(hit -> hit.getScore() >= ragProperties.getScoreThreshold())
                    .toList();

            if (hits.isEmpty()) {
                String noInfo = "当前知识库中没有找到足够相关的信息，请尝试换一种问法或上传相关文档。";
                saveAssistantMessage(conversation.getId(), noInfo, List.of());
                aiCallLogMapper.insert(newLog(userId, conversation.getId(), requestType, meta,
                        null, null, null, null, 0L, 1, null, null));
                return buildResponse(conversation.getId(), noInfo, List.of());
            }
        }

        String context = ragMode
                ? ragContextBuilder.build(hits, ragProperties.getMaxContextChunks(), ragProperties.getMaxContextChars())
                : "";
        List<CitationVO> citations = ragMode
                ? citationBuilder.build(hits, ragProperties.getMaxContextChunks())
                : List.of();

        List<ChatMessage> llmHistory = toLlmHistory(history);
        List<ChatMessage> messages = promptService.buildMessages(llmHistory, context, question);

        long start = System.currentTimeMillis();
        LlmChatResult result;
        try {
            result = llmService.chat(messages);
        } catch (BusinessException e) {
            long latency = System.currentTimeMillis() - start;
            log.error("LLM 调用失败: conversationId={}, code={}, error={}",
                    conversation.getId(), e.getCode(), e.getMessage());
            AiCallLog failLog = newLog(userId, conversation.getId(), requestType, meta,
                    llmProperties.getModel(), null, null, null, latency, 0,
                    String.valueOf(e.getCode()), truncate(e.getMessage(), 1000));
            // 失败日志使用独立事务保存；会话会随外层事务回滚，故不关联 conversation_id，避免外键锁等待
            failLog.setConversationId(null);
            aiLogService.record(failLog);
            throw new BusinessException(50210, "AI 服务暂时不可用，请稍后重试。");
        } catch (Exception e) {
            long latency = System.currentTimeMillis() - start;
            log.error("LLM 调用异常: conversationId={}, error={}", conversation.getId(), e.getMessage(), e);
            AiCallLog failLog = newLog(userId, conversation.getId(), requestType, meta,
                    llmProperties.getModel(), null, null, null, latency, 0, "50000",
                    truncate(e.getMessage(), 1000));
            failLog.setConversationId(null);
            aiLogService.record(failLog);
            throw new BusinessException(50210, "AI 服务暂时不可用，请稍后重试。");
        }
        long latency = System.currentTimeMillis() - start;

        saveAssistantMessage(conversation.getId(), result.content(), citations);
        aiCallLogMapper.insert(newLog(userId, conversation.getId(), requestType, meta,
                llmProperties.getModel(), result.promptTokens(), result.completionTokens(),
                result.totalTokens(), latency, 1, null, null));
        return buildResponse(conversation.getId(), result.content(), citations);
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

    private AiCallLog newLog(Long userId, Long conversationId, String requestType, AiLogMeta meta, String model,
                             Integer promptTokens, Integer completionTokens, Integer totalTokens,
                             Long latencyMs, int success, String errorCode, String errorMessage) {
        AiCallLog logEntry = new AiCallLog();
        logEntry.setUserId(userId);
        logEntry.setConversationId(conversationId);
        logEntry.setRequestType(requestType);
        logEntry.setWorkflowIntent(meta == null ? null : meta.workflowIntent());
        logEntry.setAgentSteps(meta == null ? null : meta.agentSteps());
        logEntry.setToolCount(meta == null ? null : meta.toolCount());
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

    private ChatResponse buildResponse(Long conversationId, String content, List<CitationVO> citations) {
        return ChatResponse.builder()
                .conversationId(conversationId)
                .message(new MessageVO("ASSISTANT", content))
                .citations(citations)
                .build();
    }

    private VectorSearchResultVO toSearchVO(QdrantHit hit) {
        Map<String, Object> payload = hit.payload();
        return VectorSearchResultVO.builder()
                .chunkId(hit.id())
                .documentId(asLong(payload.get("documentId")))
                .documentName(asString(payload.get("documentName")))
                .knowledgeBaseId(asLong(payload.get("knowledgeBaseId")))
                .chunkIndex(asInt(payload.get("chunkIndex")))
                .pageNumber(asInt(payload.get("pageNumber")))
                .content(asString(payload.get("content")))
                .fileType(asString(payload.get("fileType")))
                .score(hit.score())
                .build();
    }

    private Long asLong(Object value) {
        return value == null ? null : ((Number) value).longValue();
    }

    private Integer asInt(Object value) {
        return value == null ? null : ((Number) value).intValue();
    }

    private String asString(Object value) {
        return value == null ? null : value.toString();
    }

    private String truncate(String message, int max) {
        if (message == null) {
            return null;
        }
        return message.length() <= max ? message : message.substring(0, max);
    }
}
