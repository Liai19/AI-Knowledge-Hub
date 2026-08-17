package com.fitai.ai.workflow;

import com.fitai.ai.agent.AgentResult;
import com.fitai.ai.agent.AgentService;
import com.fitai.ai.agent.AgentStep;
import com.fitai.ai.llm.ChatMessage;
import com.fitai.ai.llm.LlmChatResult;
import com.fitai.ai.llm.LlmService;
import com.fitai.ai.log.AiLogMeta;
import com.fitai.ai.prompt.PromptService;
import com.fitai.ai.rag.RagService;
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
import com.fitai.security.SecurityUtils;
import com.fitai.service.AiLogService;
import com.fitai.vo.AgentStepVO;
import com.fitai.vo.ChatResponse;
import com.fitai.vo.MessageVO;
import com.fitai.vo.ToolCallDisplayVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/**
 * Workflow：负责“应该走哪条业务路径”。
 * Intent = RAG → RagService；TOOL → AgentService（Agent 在路径内部动态决策）；CHAT → LlmService 直接对话。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WorkflowService {

    private final IntentClassifier intentClassifier;
    private final RagService ragService;
    private final AgentService agentService;
    private final ConversationMapper conversationMapper;
    private final ConversationMessageMapper messageMapper;
    private final AiCallLogMapper aiCallLogMapper;
    private final AiLogService aiLogService;
    private final LlmService llmService;
    private final PromptService promptService;
    private final RagProperties ragProperties;
    private final LlmProperties llmProperties;
    private final CacheService cacheService;

    @Transactional
    public ChatResponse workflowChat(ChatRequest request) {
        Long userId = SecurityUtils.requireCurrentUserId();
        String question = request.getMessage().trim();
        WorkflowDecision decision = intentClassifier.classify(question);
        log.info("Workflow 路由: intent={}, confidence={}, question={}",
                decision.intent(), decision.confidence(), truncate(question, 50));

        return switch (decision.intent()) {
            case "CHAT" -> chatRoute(request, userId, question);
            case "TOOL" -> agentRoute(request);
            default -> ragService.chat(request, new AiLogMeta("AGENT", "RAG", 1, 0));
        };
    }

    private ChatResponse chatRoute(ChatRequest request, Long userId, String question) {
        Conversation conversation = resolveConversation(request, userId, question);
        List<ConversationMessage> history = messageMapper.findRecent(
                conversation.getId(), ragProperties.getConversationHistorySize());
        messageMapper.insert(newMessage(conversation.getId(), "USER", question, null));
        cacheService.evictConversationMessages(conversation.getId());

        List<ChatMessage> messages = new ArrayList<>();
        messages.add(new ChatMessage("system", promptService.systemPrompt()));
        for (ConversationMessage message : history) {
            String role = switch (message.getRole()) {
                case "USER" -> "user";
                case "ASSISTANT" -> "assistant";
                default -> null;
            };
            if (role != null && message.getContent() != null && !message.getContent().isBlank()) {
                messages.add(new ChatMessage(role, truncate(message.getContent(), ragProperties.getMaxMessageChars())));
            }
        }
        messages.add(new ChatMessage("user", question));

        long start = System.currentTimeMillis();
        LlmChatResult result;
        try {
            result = llmService.chat(messages);
        } catch (BusinessException e) {
            log.error("Workflow CHAT 失败: code={}, error={}", e.getCode(), e.getMessage());
            AiCallLog failLog = newLog(userId, conversation.getId(), "CHAT",
                    String.valueOf(e.getCode()), truncate(e.getMessage(), 1000));
            failLog.setConversationId(null);
            aiLogService.record(failLog);
            throw new BusinessException(50210, "AI 服务暂时不可用，请稍后重试。");
        }
        long latency = System.currentTimeMillis() - start;
        String answer = result.content() == null ? "" : result.content();
        messageMapper.insert(newMessage(conversation.getId(), "ASSISTANT", answer, null));
        cacheService.evictConversationMessages(conversation.getId());

        AiCallLog logEntry = newLog(userId, conversation.getId(), "CHAT", null, null);
        logEntry.setPromptTokens(result.promptTokens());
        logEntry.setCompletionTokens(result.completionTokens());
        logEntry.setTotalTokens(result.totalTokens());
        logEntry.setLatencyMs(latency);
        aiCallLogMapper.insert(logEntry);
        return ChatResponse.builder()
                .conversationId(conversation.getId())
                .message(new MessageVO("ASSISTANT", answer))
                .citations(List.of())
                .toolCalls(List.of())
                .agentSteps(List.of())
                .build();
    }

    private ChatResponse agentRoute(ChatRequest request) {
        AgentResult agentResult = agentService.run(request);
        List<AgentStepVO> stepVOs = agentResult.steps().stream()
                .map(step -> new AgentStepVO(step.step(), step.toolName(), step.arguments(),
                        step.success(), step.summary()))
                .toList();
        List<ToolCallDisplayVO> toolCalls = agentResult.steps().stream()
                .map(step -> new ToolCallDisplayVO(step.toolName(), step.arguments()))
                .toList();
        return ChatResponse.builder()
                .conversationId(agentResult.conversationId())
                .message(new MessageVO("ASSISTANT", agentResult.answer()))
                .citations(agentResult.citations())
                .toolCalls(toolCalls)
                .agentSteps(stepVOs)
                .build();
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

    private ConversationMessage newMessage(Long conversationId, String role, String content, String metadata) {
        ConversationMessage message = new ConversationMessage();
        message.setConversationId(conversationId);
        message.setRole(role);
        message.setContent(content);
        message.setMetadata(metadata);
        return message;
    }

    private AiCallLog newLog(Long userId, Long conversationId, String workflowIntent,
                             String errorCode, String errorMessage) {
        AiCallLog logEntry = new AiCallLog();
        logEntry.setUserId(userId);
        logEntry.setConversationId(conversationId);
        logEntry.setRequestType("AGENT");
        logEntry.setWorkflowIntent(workflowIntent);
        logEntry.setAgentSteps(1);
        logEntry.setToolCount(0);
        logEntry.setModel(llmProperties.getModel());
        logEntry.setSuccess(errorCode == null ? 1 : 0);
        logEntry.setErrorCode(errorCode);
        logEntry.setErrorMessage(errorMessage);
        return logEntry;
    }

    private String truncate(String message, int max) {
        if (message == null) {
            return null;
        }
        return message.length() <= max ? message : message.substring(0, max);
    }
}
