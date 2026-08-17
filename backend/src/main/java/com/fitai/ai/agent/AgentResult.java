package com.fitai.ai.agent;

import com.fitai.vo.CitationVO;

import java.util.List;

public record AgentResult(Long conversationId, String answer,
                          List<CitationVO> citations, List<AgentStep> steps) {
}
