package com.fitai.vo;

import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
public class ChatResponse {

    private Long conversationId;
    private MessageVO message;
    private List<CitationVO> citations;
    private List<ToolCallDisplayVO> toolCalls;
    private List<AgentStepVO> agentSteps;
}
