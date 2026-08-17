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

class ToolFlowIntegrationTest extends BaseIntegrationTest {

    @MockitoBean
    private LlmService llmService;

    @MockitoBean
    private EmbeddingService embeddingService;

    private String toolChatBody(Long knowledgeBaseId, String message) throws Exception {
        return objectMapper.writeValueAsString(Map.of(
                "knowledgeBaseId", knowledgeBaseId,
                "message", message,
                "mode", "tool"));
    }

    private long uploadTxt(String token, Long kbId) throws Exception {
        byte[] content = Files.readAllBytes(Path.of("..", "docs", "demo.txt").toAbsolutePath().normalize());
        MockMultipartFile file = new MockMultipartFile("file", "demo.txt", "text/plain", content);
        var result = mockMvc.perform(multipart("/api/knowledge-bases/{kbId}/documents", kbId)
                        .file(file)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .path("data").path("id").asLong();
    }

    @Test
    void functionCallingRunsRealToolAndSavesMessages() throws Exception {
        String token = register("tooluser1");
        Long kbId = createKnowledgeBase(token, "工具库");
        uploadTxt(token, kbId);

        AtomicInteger calls = new AtomicInteger();
        when(llmService.chatWithTools(anyList(), anyList())).thenAnswer(invocation -> {
            if (calls.incrementAndGet() == 1) {
                return new LlmChatResult(null,
                        List.of(new LlmToolCall("call_1", "get_knowledge_base_stats",
                                "{\"knowledgeBaseId\":" + kbId + "}")),
                        10, 5, 15);
            }
            return new LlmChatResult("该知识库共有 1 份文档。", 20, 10, 30);
        });

        var result = mockMvc.perform(post("/api/chat")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content(toolChatBody(kbId, "这个知识库有多少份文档？")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.message.content").value("该知识库共有 1 份文档。"))
                .andExpect(jsonPath("$.data.toolCalls.length()").value(1))
                .andExpect(jsonPath("$.data.toolCalls[0].name").value("get_knowledge_base_stats"))
                .andReturn();
        long conversationId = objectMapper.readTree(result.getResponse().getContentAsString())
                .path("data").path("conversationId").asLong();

        // 会话消息：USER → ASSISTANT(tool_calls) → TOOL → ASSISTANT
        var messagesResult = mockMvc.perform(get("/api/conversations/{id}/messages", conversationId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(4))
                .andExpect(jsonPath("$.data[2].role").value("TOOL"))
                .andExpect(jsonPath("$.data[2].metadata").isNotEmpty())
                .andReturn();
        String toolMetadata = objectMapper.readTree(messagesResult.getResponse().getContentAsString())
                .path("data").get(2).path("metadata").asText();
        assertTrue(toolMetadata.contains("get_knowledge_base_stats"));

        // AI 日志：TOOL_CHAT + tool_count
        var logs = aiCallLogMapper.findRecentLogs(10);
        assertEquals(1, logs.size());
        assertEquals("TOOL_CHAT", logs.get(0).getRequestType());
        assertEquals(1, logs.get(0).getToolCount());
        assertEquals(1, logs.get(0).getSuccess());
    }

    @Test
    void multipleToolCallsInOneResponseAreAllExecuted() throws Exception {
        String token = register("tooluser2");
        Long kbId = createKnowledgeBase(token, "工具库");
        long documentId = uploadTxt(token, kbId);

        AtomicInteger calls = new AtomicInteger();
        when(llmService.chatWithTools(anyList(), anyList())).thenAnswer(invocation -> {
            if (calls.incrementAndGet() == 1) {
                return new LlmChatResult(null,
                        List.of(
                                new LlmToolCall("call_1", "get_knowledge_base_stats",
                                        "{\"knowledgeBaseId\":" + kbId + "}"),
                                new LlmToolCall("call_2", "get_document",
                                        "{\"documentId\":" + documentId + "}")),
                        10, 5, 15);
            }
            return new LlmChatResult("统计与文档信息如下。", 20, 10, 30);
        });

        mockMvc.perform(post("/api/chat")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content(toolChatBody(kbId, "统计知识库并查看文档信息")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.toolCalls.length()").value(2));

        var logs = aiCallLogMapper.findRecentLogs(10);
        assertEquals(2, logs.get(0).getToolCount());
        assertEquals("TOOL_CHAT", logs.get(0).getRequestType());
    }

    @Test
    void unknownToolDoesNotCrash() throws Exception {
        String token = register("tooluser3");
        Long kbId = createKnowledgeBase(token, "工具库");

        AtomicInteger calls = new AtomicInteger();
        when(llmService.chatWithTools(anyList(), anyList())).thenAnswer(invocation -> {
            if (calls.incrementAndGet() == 1) {
                return new LlmChatResult(null,
                        List.of(new LlmToolCall("call_1", "nonexistent_tool", "{}")),
                        10, 5, 15);
            }
            return new LlmChatResult("未找到该工具，已跳过。", 20, 10, 30);
        });

        mockMvc.perform(post("/api/chat")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content(toolChatBody(kbId, "调用一个不存在的工具")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.message.content").value("未找到该工具，已跳过。"));
    }

    @Test
    void invalidToolArgumentsReturnControlledError() throws Exception {
        String token = register("tooluser4");
        Long kbId = createKnowledgeBase(token, "工具库");

        AtomicInteger calls = new AtomicInteger();
        when(llmService.chatWithTools(anyList(), anyList())).thenAnswer(invocation -> {
            if (calls.incrementAndGet() == 1) {
                return new LlmChatResult(null,
                        List.of(new LlmToolCall("call_1", "get_knowledge_base_stats", "{}")),
                        10, 5, 15);
            }
            return new LlmChatResult("参数缺失，已提示模型。", 20, 10, 30);
        });

        mockMvc.perform(post("/api/chat")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content(toolChatBody(kbId, "统计知识库")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.message.content").value("参数缺失，已提示模型。"));
    }

    @Test
    void toolPermissionDeniedReturnsControlledError() throws Exception {
        String tokenA = register("tooluser_a");
        String tokenB = register("tooluser_b");
        Long kbIdA = createKnowledgeBase(tokenA, "A 的库");
        createKnowledgeBase(tokenB, "B 的库");

        AtomicInteger calls = new AtomicInteger();
        when(llmService.chatWithTools(anyList(), anyList())).thenAnswer(invocation -> {
            if (calls.incrementAndGet() == 1) {
                // 模型错误地传入了 A 的知识库 ID，由 B 执行 → 工具内部拒绝
                return new LlmChatResult(null,
                        List.of(new LlmToolCall("call_1", "search_knowledge_base",
                                "{\"knowledgeBaseId\":" + kbIdA + ",\"query\":\"年假\"}")),
                        10, 5, 15);
            }
            return new LlmChatResult("无权访问该知识库，已提示。", 20, 10, 30);
        });
        when(embeddingService.embedText(any())).thenReturn(List.of(0.1f, 0.2f, 0.3f));

        mockMvc.perform(post("/api/chat")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType("application/json")
                        .content(toolChatBody(kbIdA, "检索知识库")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.message.content").value("无权访问该知识库，已提示。"));
    }

    @Test
    void searchToolProducesCitations() throws Exception {
        String token = register("tooluser5");
        Long kbId = createKnowledgeBase(token, "工具库");
        uploadTxt(token, kbId);

        when(embeddingService.embedText(any())).thenReturn(List.of(0.1f, 0.2f, 0.3f));
        when(qdrantService.search(anyList(), eq(kbId), anyInt()))
                .thenReturn(List.of(new QdrantHit("chunk-uuid", 0.72, Map.of(
                        "chunkId", 1L,
                        "documentId", 10L,
                        "knowledgeBaseId", kbId,
                        "chunkIndex", 0,
                        "pageNumber", 2,
                        "content", "年假按累计工作年限计算。",
                        "documentName", "demo.txt",
                        "fileType", "TXT"))));

        AtomicInteger calls = new AtomicInteger();
        when(llmService.chatWithTools(anyList(), anyList())).thenAnswer(invocation -> {
            if (calls.incrementAndGet() == 1) {
                return new LlmChatResult(null,
                        List.of(new LlmToolCall("call_1", "search_knowledge_base",
                                "{\"knowledgeBaseId\":" + kbId + ",\"query\":\"年假\"}")),
                        10, 5, 15);
            }
            return new LlmChatResult("年假按累计工作年限计算。", 20, 10, 30);
        });

        mockMvc.perform(post("/api/chat")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content(toolChatBody(kbId, "年假怎么计算？")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.citations.length()").value(1))
                .andExpect(jsonPath("$.data.citations[0].documentName").value("demo.txt"))
                .andExpect(jsonPath("$.data.citations[0].score").value(0.72));
    }
}
