package com.fitai.ai.agent;

import com.fitai.ai.llm.ChatMessage;
import com.fitai.ai.llm.LlmChatResult;
import com.fitai.ai.llm.LlmService;
import com.fitai.ai.llm.LlmToolCall;
import com.fitai.ai.tool.ToolRegistry;
import com.fitai.ai.tool.ToolResult;
import com.fitai.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AgentLoopTest {

    private LlmService llmService;
    private ToolRegistry toolRegistry;
    private AgentLoop agentLoop;

    @BeforeEach
    void setUp() {
        llmService = mock(LlmService.class);
        toolRegistry = mock(ToolRegistry.class);
        when(toolRegistry.execute(org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.any()))
                .thenReturn(ToolResult.ok("tool", "{\"ok\":true}"));
        agentLoop = new AgentLoop(llmService, toolRegistry);
    }

    private AgentContext context() {
        AgentContext context = new AgentContext(1L, 1L, 1L, "测试问题");
        context.getMessages().add(new ChatMessage("system", "test"));
        context.getMessages().add(new ChatMessage("user", "测试问题"));
        return context;
    }

    @Test
    void finalAnswerWithoutTools() {
        when(llmService.chatWithTools(anyList(), anyList()))
                .thenReturn(new LlmChatResult("直接回答", 1, 1, 2));

        LlmChatResult result = agentLoop.run(context(), 5, 10, 30000);
        assertEquals("直接回答", result.content());
        assertEquals(2, result.totalTokens());
    }

    @Test
    void toolResultPassedToNextRound() {
        when(llmService.chatWithTools(anyList(), anyList())).thenAnswer(invocation -> {
            List<ChatMessage> messages = invocation.getArgument(0);
            boolean hasToolResult = messages.stream().anyMatch(m -> "tool".equals(m.role()));
            if (!hasToolResult) {
                return new LlmChatResult(null,
                        List.of(new LlmToolCall("call_1", "get_knowledge_base_stats",
                                "{\"knowledgeBaseId\":1}")),
                        1, 1, 2);
            }
            return new LlmChatResult("统计结果已获取。", 2, 2, 4);
        });

        AgentContext context = context();
        LlmChatResult result = agentLoop.run(context, 5, 10, 30000);
        assertEquals("统计结果已获取。", result.content());
        assertEquals(1, context.getSteps().size());
        assertTrue(context.getMessages().stream().anyMatch(m -> "tool".equals(m.role())));
    }

    @Test
    void maxStepsExceeded() {
        AtomicInteger round = new AtomicInteger();
        when(llmService.chatWithTools(anyList(), anyList())).thenAnswer(invocation -> {
            int r = round.incrementAndGet();
            return new LlmChatResult(null,
                    List.of(new LlmToolCall("call_" + r, "get_knowledge_base_stats",
                            "{\"knowledgeBaseId\":" + r + "}")),
                    1, 1, 2);
        });

        BusinessException e = assertThrows(BusinessException.class,
                () -> agentLoop.run(context(), 3, 10, 30000));
        assertEquals(50211, e.getCode());
    }

    @Test
    void maxToolCallsExceeded() {
        AtomicInteger round = new AtomicInteger();
        when(llmService.chatWithTools(anyList(), anyList())).thenAnswer(invocation -> {
            int r = round.incrementAndGet();
            return new LlmChatResult(null,
                    List.of(new LlmToolCall("call_" + r, "get_knowledge_base_stats",
                            "{\"knowledgeBaseId\":" + r + "}")),
                    1, 1, 2);
        });

        BusinessException e = assertThrows(BusinessException.class,
                () -> agentLoop.run(context(), 10, 2, 30000));
        assertEquals(50213, e.getCode());
    }

    @Test
    void timeoutTerminates() {
        BusinessException e = assertThrows(BusinessException.class,
                () -> agentLoop.run(context(), 5, 10, 0));
        assertEquals(50212, e.getCode());
    }

    @Test
    void duplicateToolCallDetected() {
        when(llmService.chatWithTools(anyList(), anyList()))
                .thenReturn(new LlmChatResult(null,
                        List.of(new LlmToolCall("call_1", "get_knowledge_base_stats",
                                "{\"knowledgeBaseId\":1}")),
                        1, 1, 2));

        BusinessException e = assertThrows(BusinessException.class,
                () -> agentLoop.run(context(), 5, 10, 30000));
        assertEquals(50214, e.getCode());
    }
}
