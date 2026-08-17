package com.fitai.controller;

import com.fitai.ai.embedding.EmbeddingService;
import com.fitai.ai.llm.LlmChatResult;
import com.fitai.ai.llm.LlmService;
import com.fitai.entity.AiCallLog;
import com.fitai.exception.BusinessException;
import com.fitai.mapper.AiCallLogMapper;
import com.fitai.support.BaseIntegrationTest;
import com.fitai.vector.QdrantHit;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class RagFlowIntegrationTest extends BaseIntegrationTest {

    @MockitoBean
    private LlmService llmService;

    @MockitoBean
    private EmbeddingService embeddingService;

    @Autowired
    private AiCallLogMapper aiCallLogMapper;

    private Map<String, Object> payload(Long knowledgeBaseId) {
        return Map.of(
                "chunkId", 1L,
                "documentId", 10L,
                "knowledgeBaseId", knowledgeBaseId,
                "chunkIndex", 5,
                "pageNumber", 2,
                "content", "年假按照累计工作年限计算。",
                "documentName", "员工手册.pdf",
                "fileType", "PDF");
    }

    private String chatBody(Long conversationId, Long knowledgeBaseId, String message, String mode) throws Exception {
        Map<String, Object> body = new java.util.LinkedHashMap<>();
        if (conversationId != null) {
            body.put("conversationId", conversationId);
        }
        body.put("knowledgeBaseId", knowledgeBaseId);
        body.put("message", message);
        body.put("mode", mode);
        return objectMapper.writeValueAsString(body);
    }

    @Test
    void ragChatReturnsAnswerWithCitationsFromSearch() throws Exception {
        String token = register("raguser1");
        Long kbId = createKnowledgeBase(token, "RAG 测试库");
        when(embeddingService.embedText("公司的年假怎么计算？")).thenReturn(List.of(0.1f, 0.2f, 0.3f));
        when(qdrantService.search(anyList(), eq(kbId), anyInt()))
                .thenReturn(List.of(new QdrantHit("chunk-uuid", 0.687, payload(kbId))));
        when(llmService.chat(anyList()))
                .thenReturn(new LlmChatResult("根据员工手册，年假按累计工作年限计算。", 100, 50, 150));

        mockMvc.perform(post("/api/chat")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content(chatBody(null, kbId, "公司的年假怎么计算？", "rag")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.message.role").value("ASSISTANT"))
                .andExpect(jsonPath("$.data.message.content").value("根据员工手册，年假按累计工作年限计算。"))
                .andExpect(jsonPath("$.data.citations.length()").value(1))
                .andExpect(jsonPath("$.data.citations[0].documentName").value("员工手册.pdf"))
                .andExpect(jsonPath("$.data.citations[0].pageNumber").value(2))
                .andExpect(jsonPath("$.data.citations[0].score").value(0.687));

        // 会话与消息保存
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/conversations").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.data.length()").value(1));

        // AI 日志保存（真实 usage）
        var logs = aiCallLogMapper.findRecentLogs(10);
        assertEquals(1, logs.size());
        assertEquals("RAG_CHAT", logs.get(0).getRequestType());
        assertEquals(100, logs.get(0).getPromptTokens());
        assertEquals(150, logs.get(0).getTotalTokens());
        assertEquals(1, logs.get(0).getSuccess());
    }

    @Test
    void noResultsDoesNotCallLlm() throws Exception {
        String token = register("raguser2");
        Long kbId = createKnowledgeBase(token, "RAG 测试库");
        when(embeddingService.embedText(any())).thenReturn(List.of(0.1f, 0.2f, 0.3f));
        when(qdrantService.search(anyList(), eq(kbId), anyInt())).thenReturn(List.of());

        mockMvc.perform(post("/api/chat")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content(chatBody(null, kbId, "完全不相关的内容", "rag")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.citations.length()").value(0))
                .andExpect(jsonPath("$.data.message.content")
                        .value("当前知识库中没有找到足够相关的信息，请尝试换一种问法或上传相关文档。"));

        verify(llmService, never()).chat(anyList());
    }

    @Test
    void crossUserKnowledgeBaseIsForbidden() throws Exception {
        String tokenA = register("raguser_a");
        String tokenB = register("raguser_b");
        Long kbId = createKnowledgeBase(tokenA, "A 的库");

        mockMvc.perform(post("/api/chat")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType("application/json")
                        .content(chatBody(null, kbId, "年假怎么算", "rag")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(40301));

        verify(llmService, never()).chat(anyList());
    }

    @Test
    void plainChatModeSkipsRetrieval() throws Exception {
        String token = register("raguser3");
        when(llmService.chat(anyList()))
                .thenReturn(new LlmChatResult("你好！有什么可以帮你？", 10, 10, 20));

        mockMvc.perform(post("/api/chat")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content(chatBody(null, null, "你好", "plain")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.citations.length()").value(0))
                .andExpect(jsonPath("$.data.message.content").value("你好！有什么可以帮你？"));

        verify(llmService).chat(anyList());
        verify(qdrantService, never()).search(anyList(), any(), anyInt());
    }

    @Test
    void llmErrorReturnsFriendlyMessageAndLogsFailure() throws Exception {
        String token = register("raguser4");
        Long kbId = createKnowledgeBase(token, "RAG 测试库");
        when(embeddingService.embedText(any())).thenReturn(List.of(0.1f, 0.2f, 0.3f));
        when(qdrantService.search(anyList(), eq(kbId), anyInt()))
                .thenReturn(List.of(new QdrantHit("chunk-uuid", 0.7, payload(kbId))));
        when(llmService.chat(anyList()))
                .thenThrow(new BusinessException(42901, "LLM API 请求被限流（429），请稍后重试"));

        mockMvc.perform(post("/api/chat")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content(chatBody(null, kbId, "年假怎么算", "rag")))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.code").value(50210))
                .andExpect(jsonPath("$.message").value("AI 服务暂时不可用，请稍后重试。"));

        var logs = aiCallLogMapper.findRecentLogs(10);
        assertEquals(1, logs.size());
        assertEquals(0, logs.get(0).getSuccess());
        assertEquals("42901", logs.get(0).getErrorCode());
    }

    @Test
    void multiTurnPassesHistoryToLlm() throws Exception {
        String token = register("raguser5");
        Long kbId = createKnowledgeBase(token, "RAG 测试库");
        when(embeddingService.embedText(any())).thenReturn(List.of(0.1f, 0.2f, 0.3f));
        when(qdrantService.search(anyList(), eq(kbId), anyInt()))
                .thenReturn(List.of(new QdrantHit("chunk-uuid", 0.7, payload(kbId))));
        when(llmService.chat(anyList()))
                .thenReturn(new LlmChatResult("年假按累计工作年限计算。", 10, 10, 20));

        var first = mockMvc.perform(post("/api/chat")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content(chatBody(null, kbId, "公司的年假怎么计算？", "rag")))
                .andExpect(status().isOk())
                .andReturn();
        long conversationId = objectMapper.readTree(first.getResponse().getContentAsString())
                .path("data").path("conversationId").asLong();

        ArgumentCaptor<List> captor = ArgumentCaptor.forClass(List.class);
        verify(llmService, org.mockito.Mockito.times(1)).chat(captor.capture());
        int firstSize = captor.getValue().size();
        assertEquals(2, firstSize, "第一轮：system + user");

        mockMvc.perform(post("/api/chat")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content(chatBody(conversationId, kbId, "那工作五年呢？", "rag")))
                .andExpect(status().isOk());

        ArgumentCaptor<List> secondCaptor = ArgumentCaptor.forClass(List.class);
        verify(llmService, org.mockito.Mockito.times(2)).chat(secondCaptor.capture());
        List secondMessages = secondCaptor.getAllValues().get(1);
        assertEquals(4, secondMessages.size(), "第二轮：system + user1 + assistant1 + user2");
        assertTrue(secondMessages.toString().contains("公司的年假怎么计算？"),
                "第二轮应携带第一轮历史消息");
    }
}
