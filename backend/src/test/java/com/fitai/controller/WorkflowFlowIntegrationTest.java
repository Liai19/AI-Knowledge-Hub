package com.fitai.controller;

import com.fitai.ai.embedding.EmbeddingService;
import com.fitai.ai.llm.LlmChatResult;
import com.fitai.ai.llm.LlmService;
import com.fitai.ai.llm.LlmToolCall;
import com.fitai.support.BaseIntegrationTest;
import com.fitai.vector.QdrantHit;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class WorkflowFlowIntegrationTest extends BaseIntegrationTest {

    @MockitoBean
    private LlmService llmService;

    @MockitoBean
    private EmbeddingService embeddingService;

    private String agentBody(Long knowledgeBaseId, String message) throws Exception {
        java.util.LinkedHashMap<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("knowledgeBaseId", knowledgeBaseId);
        body.put("message", message);
        body.put("mode", "agent");
        return objectMapper.writeValueAsString(body);
    }

    private Map<String, Object> payload(Long knowledgeBaseId) {
        return Map.of(
                "chunkId", 1L,
                "documentId", 10L,
                "knowledgeBaseId", knowledgeBaseId,
                "chunkIndex", 1,
                "pageNumber", 2,
                "content", "年假按累计工作年限计算。",
                "documentName", "demo.pdf",
                "fileType", "PDF");
    }

    @Test
    void workflowRagIntentRoutesToRag() throws Exception {
        String token = register("wfuser1");
        Long kbId = createKnowledgeBase(token, "工作流库");
        AtomicInteger chatCalls = new AtomicInteger();
        when(llmService.chat(anyList())).thenAnswer(invocation -> {
            if (chatCalls.incrementAndGet() == 1) {
                return new LlmChatResult("{\"intent\":\"RAG\",\"confidence\":0.95}", 1, 1, 2);
            }
            return new LlmChatResult("年假按累计工作年限计算。", 10, 5, 15);
        });
        when(embeddingService.embedText(any())).thenReturn(List.of(0.1f, 0.2f, 0.3f));
        when(qdrantService.search(anyList(), eq(kbId), anyInt()))
                .thenReturn(List.of(new QdrantHit("chunk-uuid", 0.72, payload(kbId))));

        mockMvc.perform(post("/api/chat")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content(agentBody(kbId, "员工手册中年假怎么计算？")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.message.content").value("年假按累计工作年限计算。"))
                .andExpect(jsonPath("$.data.citations.length()").value(1));

        var logs = aiCallLogMapper.findRecentLogs(10);
        assertEquals("AGENT", logs.get(0).getRequestType());
        assertEquals("RAG", logs.get(0).getWorkflowIntent());
        assertEquals(1, logs.get(0).getAgentSteps());
        assertEquals(0, logs.get(0).getToolCount());
    }

    @Test
    void workflowToolIntentRunsAgentLoop() throws Exception {
        String token = register("wfuser2");
        Long kbId = createKnowledgeBase(token, "工作流库");
        AtomicInteger chatCalls = new AtomicInteger();
        when(llmService.chat(anyList())).thenAnswer(invocation -> {
            chatCalls.incrementAndGet();
            return new LlmChatResult("{\"intent\":\"TOOL\",\"confidence\":0.9}", 1, 1, 2);
        });
        AtomicInteger agentCalls = new AtomicInteger();
        when(llmService.chatWithTools(anyList(), anyList())).thenAnswer(invocation -> {
            if (agentCalls.incrementAndGet() == 1) {
                return new LlmChatResult(null,
                        List.of(new LlmToolCall("call_1", "get_knowledge_base_stats",
                                "{\"knowledgeBaseId\":" + kbId + "}")),
                        10, 5, 15);
            }
            return new LlmChatResult("该知识库共有 0 份文档。", 20, 10, 30);
        });

        var result = mockMvc.perform(post("/api/chat")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content(agentBody(kbId, "这个知识库有多少份文档？")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.agentSteps.length()").value(1))
                .andExpect(jsonPath("$.data.agentSteps[0].toolName").value("get_knowledge_base_stats"))
                .andReturn();
        long conversationId = objectMapper.readTree(result.getResponse().getContentAsString())
                .path("data").path("conversationId").asLong();

        var logs = aiCallLogMapper.findRecentLogs(10);
        assertEquals("AGENT", logs.get(0).getRequestType());
        assertEquals("TOOL", logs.get(0).getWorkflowIntent());
        assertEquals(2, logs.get(0).getAgentSteps());
        assertEquals(1, logs.get(0).getToolCount());

        // 会话消息：USER → ASSISTANT(tool_calls) → TOOL → ASSISTANT
        mockMvc.perform(get("/api/conversations/{id}/messages", conversationId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(4))
                .andExpect(jsonPath("$.data[2].role").value("TOOL"));
    }

    @Test
    void workflowChatIntentUsesLlmDirectly() throws Exception {
        String token = register("wfuser3");
        AtomicInteger chatCalls = new AtomicInteger();
        when(llmService.chat(anyList())).thenAnswer(invocation -> {
            if (chatCalls.incrementAndGet() == 1) {
                return new LlmChatResult("{\"intent\":\"CHAT\",\"confidence\":0.98}", 1, 1, 2);
            }
            return new LlmChatResult("你好！我是知识库助手。", 5, 5, 10);
        });

        mockMvc.perform(post("/api/chat")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content(agentBody(null, "你好，请介绍一下你自己")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.message.content").value("你好！我是知识库助手。"))
                .andExpect(jsonPath("$.data.toolCalls.length()").value(0));

        var logs = aiCallLogMapper.findRecentLogs(10);
        assertEquals("CHAT", logs.get(0).getWorkflowIntent());
        assertEquals(0, logs.get(0).getToolCount());
    }

    @Test
    void invalidClassifierOutputFallsBackToRag() throws Exception {
        String token = register("wfuser4");
        Long kbId = createKnowledgeBase(token, "工作流库");
        AtomicInteger chatCalls = new AtomicInteger();
        when(llmService.chat(anyList())).thenAnswer(invocation -> {
            if (chatCalls.incrementAndGet() == 1) {
                return new LlmChatResult("抱歉，我无法理解这个请求", 1, 1, 2);
            }
            return new LlmChatResult("按知识库内容回答。", 10, 5, 15);
        });
        when(embeddingService.embedText(any())).thenReturn(List.of(0.1f, 0.2f, 0.3f));
        when(qdrantService.search(anyList(), eq(kbId), anyInt()))
                .thenReturn(List.of(new QdrantHit("chunk-uuid", 0.8, payload(kbId))));

        mockMvc.perform(post("/api/chat")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content(agentBody(kbId, "年假怎么计算？")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.message.content").value("按知识库内容回答。"));

        var logs = aiCallLogMapper.findRecentLogs(10);
        assertEquals("RAG", logs.get(0).getWorkflowIntent());
    }

    @Test
    void agentToolPermissionDeniedIsHandled() throws Exception {
        String token = register("wfuser5");
        createKnowledgeBase(token, "工作流库");
        when(llmService.chat(anyList()))
                .thenReturn(new LlmChatResult("{\"intent\":\"TOOL\",\"confidence\":0.9}", 1, 1, 2));
        AtomicInteger agentCalls = new AtomicInteger();
        when(llmService.chatWithTools(anyList(), anyList())).thenAnswer(invocation -> {
            if (agentCalls.incrementAndGet() == 1) {
                // 模型传入不存在的知识库 ID → 工具内部权限/存在性校验拒绝
                return new LlmChatResult(null,
                        List.of(new LlmToolCall("call_1", "search_knowledge_base",
                                "{\"knowledgeBaseId\":99999,\"query\":\"年假\"}")),
                        10, 5, 15);
            }
            return new LlmChatResult("知识库不存在，无法检索。", 20, 10, 30);
        });

        mockMvc.perform(post("/api/chat")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content(agentBody(1L, "检索知识库")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.message.content").value("知识库不存在，无法检索。"));

        var logs = aiCallLogMapper.findRecentLogs(10);
        assertEquals(1, logs.get(0).getSuccess());
        assertEquals(1, logs.get(0).getToolCount());
    }
}
