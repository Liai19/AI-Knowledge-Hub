package com.fitai.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitai.ai.embedding.EmbeddingService;
import com.fitai.ai.llm.LlmChatResult;
import com.fitai.ai.llm.LlmService;
import com.fitai.mapper.AiCallLogMapper;
import com.fitai.mapper.ConversationMapper;
import com.fitai.mapper.ConversationMessageMapper;
import com.fitai.mapper.DocumentChunkMapper;
import com.fitai.mapper.DocumentMapper;
import com.fitai.mapper.KnowledgeBaseMapper;
import com.fitai.mapper.UserMapper;
import com.fitai.vector.QdrantProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.client.RestClient;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 真实链路集成测试：H2 DB + 真实 Qdrant（测试 Collection）+ Mock Embedding / Mock LLM。
 * 验证 DB → 索引 → Qdrant 检索 → RAG Service → Citation 全链路。
 * 前置条件：本地 Qdrant 已通过 docker compose 启动。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RagRealChainIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private QdrantProperties qdrantProperties;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private KnowledgeBaseMapper knowledgeBaseMapper;

    @Autowired
    private DocumentMapper documentMapper;

    @Autowired
    private DocumentChunkMapper chunkMapper;

    @Autowired
    private ConversationMapper conversationMapper;

    @Autowired
    private ConversationMessageMapper messageMapper;

    @Autowired
    private AiCallLogMapper aiCallLogMapper;

    @MockitoBean
    private LlmService llmService;

    @MockitoBean
    private EmbeddingService embeddingService;

    @BeforeEach
    void cleanUp() throws Exception {
        aiCallLogMapper.deleteAll();
        messageMapper.deleteAll();
        conversationMapper.deleteAll();
        chunkMapper.deleteAll();
        documentMapper.deleteAll();
        knowledgeBaseMapper.deleteAll();
        userMapper.deleteAll();

        RestClient client = RestClient.builder().baseUrl(qdrantProperties.getUrl()).build();
        try {
            client.delete().uri("/collections/{name}", qdrantProperties.getCollection())
                    .retrieve().toBodilessEntity();
        } catch (Exception ignored) {
            // 集合不存在则忽略
        }
    }

    private String register(String username) throws Exception {
        var result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("username", username, "password", "secret123"))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .path("data").path("token").asText();
    }

    private Long createKnowledgeBase(String token, String name) throws Exception {
        var result = mockMvc.perform(post("/api/knowledge-bases")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", name))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .path("data").path("id").asLong();
    }

    @Test
    void realQdrantChainIndexSearchAndChat() throws Exception {
        String token = register("realtestuser");
        Long kbId = createKnowledgeBase(token, "真实链路库");

        // 固定向量（维度 3），确保可重复
        when(embeddingService.embedTexts(anyList())).thenAnswer(invocation -> {
            List<String> inputs = invocation.getArgument(0);
            return inputs.stream().map(text -> List.of(0.1f, 0.2f, 0.3f)).toList();
        });
        when(embeddingService.embedText(org.mockito.ArgumentMatchers.any()))
                .thenReturn(List.of(0.1f, 0.2f, 0.3f));
        when(embeddingService.getDimension()).thenReturn(3);

        // 上传 demo.txt 并建立真实索引（写入真实 Qdrant 测试 Collection）
        byte[] content = Files.readAllBytes(Path.of("..", "docs", "demo.txt").toAbsolutePath().normalize());
        MockMultipartFile file = new MockMultipartFile("file", "demo.txt", "text/plain", content);
        var uploadResult = mockMvc.perform(multipart("/api/knowledge-bases/{kbId}/documents", kbId)
                        .file(file)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode doc = objectMapper.readTree(uploadResult.getResponse().getContentAsString()).path("data");
        long documentId = doc.path("id").asLong();
        int chunkCount = doc.path("chunkCount").asInt();
        assertTrue(chunkCount > 0);

        mockMvc.perform(post("/api/documents/{id}/index", documentId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.indexed").value(chunkCount));

        // 真实 Qdrant 中点数应与 Chunk 数一致
        RestClient client = RestClient.builder().baseUrl(qdrantProperties.getUrl()).build();
        JsonNode collection = client.get()
                .uri("/collections/{name}", qdrantProperties.getCollection())
                .retrieve().body(JsonNode.class);
        assertEquals(chunkCount, collection.path("result").path("points_count").asInt());

        // LLM Mock 返回答案
        when(llmService.chat(anyList()))
                .thenReturn(new LlmChatResult("根据产品技术文档，系统采用前后端分离架构。", 50, 20, 70));

        // 真实 RAG Chat：真实 Qdrant 检索 → Context → Mock LLM → Citation
        var chatResult = mockMvc.perform(post("/api/chat")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "knowledgeBaseId", kbId,
                                "message", "系统采用什么架构？",
                                "mode", "rag"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.message.role").value("ASSISTANT"))
                .andReturn();
        JsonNode chatData = objectMapper.readTree(chatResult.getResponse().getContentAsString()).path("data");
        assertTrue(chatData.path("citations").size() > 0, "真实 Qdrant 检索应返回引用");
        assertFalse(chatData.path("citations").get(0).path("documentName").asText().isBlank());

        // AI 日志落库
        Long userId = userMapper.findByUsername("realtestuser").getId();
        assertTrue(aiCallLogMapper.countByUserId(userId) > 0);
    }
}
