package com.fitai.ai.agent;

import com.fitai.ai.llm.ChatMessage;
import com.fitai.vo.CitationVO;
import lombok.Getter;

import java.util.ArrayList;
import java.util.List;

/**
 * Agent 运行状态：用户/会话/知识库上下文 + 消息 + 已执行步骤 + 引用。
 */
@Getter
public class AgentContext {

    private final Long userId;
    private final Long conversationId;
    private final Long knowledgeBaseId;
    private final String originalQuestion;
    private final List<ChatMessage> messages = new ArrayList<>();
    private final List<AgentStep> steps = new ArrayList<>();
    private final List<CitationVO> citations = new ArrayList<>();
    private int step = 0;
    private int toolCallsTotal = 0;

    public AgentContext(Long userId, Long conversationId, Long knowledgeBaseId, String originalQuestion) {
        this.userId = userId;
        this.conversationId = conversationId;
        this.knowledgeBaseId = knowledgeBaseId;
        this.originalQuestion = originalQuestion;
    }

    public void incrementStep() {
        step++;
    }

    public void incrementToolCalls() {
        toolCallsTotal++;
    }
}
