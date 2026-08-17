package com.fitai.ai.agent;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitai.ai.llm.ChatMessage;
import com.fitai.ai.llm.LlmChatResult;
import com.fitai.ai.llm.LlmService;
import com.fitai.ai.prompt.PromptService;
import com.fitai.cache.CacheService;
import com.fitai.config.AgentProperties;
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
 * Agent 服务：准备上下文 → AgentLoop 决策循环 → 持久化消息与 AGENT 日志 → 返回结果。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AgentService {

    private final ConversationMapper conversationMapper;
    private final ConversationMessageMapper messageMapper;
    private final AiCallLogMapper aiCallLogMapper;
    private final AiLogService aiLogService;
    private final KnowledgeBaseMapper knowledgeBaseMapper;
    private final LlmService llmService;
    private final PromptService promptService;
    private final AgentLoop agentLoop;
    private final AgentProperties agentProperties;
    private final RagProperties ragProperties;
    private final LlmProperties llmProperties;
    private final ObjectMapper objectMapper;
    private final CacheService cacheService;

    @Transactional
    public AgentResult run(ChatRequest request) {
        Long userId = SecurityUtils.requireCurrentUserId();
        String question = request.getMessage().trim();
        Conversation conversation = resolveConversation(request, userId, question);
        List<ConversationMessage> history = messageMapper.findRecent(
                conversation.getId(), ragProperties.getConversationHistorySize());
        messageMapper.insert(newMessage(conversation.getId(), "USER", question, null));
        cacheService.evictConversationMessages(conversation.getId());

        AgentContext context = new AgentContext(
                userId, conversation.getId(), request.getKnowledgeBaseId(), question);
        context.getMessages().add(new ChatMessage("system", agentSystemPrompt(userId, request.getKnowledgeBaseId())));
        context.getMessages().addAll(toLlmHistory(history));
        context.getMessages().add(new ChatMessage("user", question));

        long start = System.currentTimeMillis();
        LlmChatResult result;
        try {
            result = agentLoop.run(context,
                    agentProperties.getMaxSteps(),
                    agentProperties.getMaxToolCalls(),
                    agentProperties.getTimeoutSeconds() * 1000L);
        } catch (BusinessException e) {
            long latency = System.currentTimeMillis() - start;
            log.error("Agent 执行失败: conversationId={}, code={}, error={}",
                    conversation.getId(), e.getCode(), e.getMessage());
            AiCallLog failLog = newLog(userId, conversation.getId(), String.valueOf(e.getCode()),
                    truncate(e.getMessage(), 1000), context.getStep(), context.getToolCallsTotal());
            failLog.setConversationId(null);
            aiLogService.record(failLog);
            if (e.getCode() == 50211 || e.getCode() == 50212 || e.getCode() == 50213 || e.getCode() == 50214) {
                throw e;
            }
            throw new BusinessException(50210, "AI 服务暂时不可用，请稍后重试。");
        } catch (Exception e) {
            long latency = System.currentTimeMillis() - start;
            log.error("Agent 执行异常: conversationId={}, error={}", conversation.getId(), e.getMessage(), e);
            AiCallLog failLog = newLog(userId, conversation.getId(), "50000",
                    truncate(e.getMessage(), 1000), context.getStep(), context.getToolCallsTotal());
            failLog.setConversationId(null);
            aiLogService.record(failLog);
            throw new BusinessException(50210, "AI 服务暂时不可用，请稍后重试。");
        }

        long latency = System.currentTimeMillis() - start;
        persistAgentSteps(conversation.getId(), context.getSteps());
        String finalAnswer = result.content() == null ? "" : result.content();
        saveAssistantMessage(conversation.getId(), finalAnswer, context.getCitations());
        AiCallLog logEntry = newLog(userId, conversation.getId(), null,
                null, context.getStep(), context.getToolCallsTotal());
        logEntry.setPromptTokens(result.promptTokens());
        logEntry.setCompletionTokens(result.completionTokens());
        logEntry.setTotalTokens(result.totalTokens());
        logEntry.setLatencyMs(latency);
        aiCallLogMapper.insert(logEntry);
        return new AgentResult(conversation.getId(), finalAnswer, context.getCitations(), context.getSteps());
    }

    private String agentSystemPrompt(Long userId, Long selectedKnowledgeBaseId) {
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
                + "\n\n你是一个具备工具调用能力的智能 Agent。"
                + "你可以通过工具获取知识库内容、文档信息与统计信息；"
                + "每次执行工具后观察结果，如果结果已足够回答用户问题就直接给出最终答案，不要重复调用同一工具；"
                + "如果工具失败或结果不足，可以换一个工具或明确告知用户。"
                + "\n当前用户可用的知识库列表：" + kbList + hint
                + "\n需要调用 search_knowledge_base 或 get_knowledge_base_stats 时，"
                + "必须使用列表中真实存在的 knowledgeBaseId。";
    }

    private void persistAgentSteps(Long conversationId, List<AgentStep> steps) {
        Map<Integer, List<AgentStep>> byStep = steps.stream()
                .collect(Collectors.groupingBy(AgentStep::step, LinkedHashMap::new, Collectors.toList()));
        for (Map.Entry<Integer, List<AgentStep>> entry : byStep.entrySet()) {
            List<Map<String, Object>> calls = entry.getValue().stream()
                    .map(step -> {
                        Map<String, Object> item = new LinkedHashMap<>();
                        item.put("name", step.toolName());
                        item.put("arguments", step.arguments());
                        return item;
                    })
                    .toList();
            saveAssistantWithToolCalls(conversationId, "", calls);
            for (AgentStep step : entry.getValue()) {
                saveToolMessage(conversationId, step.toolName(), step.arguments(), step.success(), step.result());
            }
        }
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

    private void saveAssistantWithToolCalls(Long conversationId, String content, List<Map<String, Object>> toolCalls) {
        try {
            String metadata = objectMapper.writeValueAsString(Map.of("toolCalls", toolCalls));
            messageMapper.insert(newMessage(conversationId, "ASSISTANT", content, metadata));
            cacheService.evictConversationMessages(conversationId);
        } catch (Exception e) {
            log.warn("保存 Agent 助手消息失败: {}", e.getMessage());
        }
    }

    private void saveToolMessage(Long conversationId, String toolName, String arguments, boolean success, String result) {
        try {
            Map<String, Object> metadata = new LinkedHashMap<>();
            metadata.put("toolName", toolName);
            metadata.put("arguments", arguments);
            metadata.put("success", success);
            metadata.put("result", result);
            String metadataJson = objectMapper.writeValueAsString(metadata);
            String content = success ? result : "{\"error\": \"" + escapeJson(result) + "\"}";
            messageMapper.insert(newMessage(conversationId, "TOOL", content, metadataJson));
            cacheService.evictConversationMessages(conversationId);
        } catch (Exception e) {
            log.warn("保存 Agent Tool 消息失败: {}", e.getMessage());
        }
    }

    private void saveAssistantMessage(Long conversationId, String content, List<com.fitai.vo.CitationVO> citations) {
        String metadata = null;
        try {
            metadata = objectMapper.writeValueAsString(citations);
        } catch (Exception e) {
            log.warn("序列化引用信息失败: {}", e.getMessage());
        }
        messageMapper.insert(newMessage(conversationId, "ASSISTANT", content, metadata));
        cacheService.evictConversationMessages(conversationId);
    }

    private AiCallLog newLog(Long userId, Long conversationId, String errorCode, String errorMessage,
                             int agentSteps, int toolCount) {
        AiCallLog logEntry = new AiCallLog();
        logEntry.setUserId(userId);
        logEntry.setConversationId(conversationId);
        logEntry.setRequestType("AGENT");
        logEntry.setWorkflowIntent("TOOL");
        logEntry.setAgentSteps(agentSteps);
        logEntry.setToolCount(toolCount);
        logEntry.setModel(llmProperties.getModel());
        logEntry.setSuccess(errorCode == null ? 1 : 0);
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
