package com.fitai.support;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitai.mapper.DocumentChunkMapper;
import com.fitai.mapper.DocumentMapper;
import com.fitai.mapper.KnowledgeBaseMapper;
import com.fitai.mapper.UserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import com.fitai.vector.QdrantService;
import com.fitai.mapper.AiCallLogMapper;
import com.fitai.mapper.ConversationMapper;
import com.fitai.mapper.ConversationMessageMapper;

import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class BaseIntegrationTest {

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected ObjectMapper objectMapper;

    @Autowired
    protected UserMapper userMapper;

    @Autowired
    protected KnowledgeBaseMapper knowledgeBaseMapper;

    @Autowired
    protected DocumentMapper documentMapper;

    @Autowired
    protected DocumentChunkMapper chunkMapper;

    @Autowired
    protected ConversationMapper conversationMapper;

    @Autowired
    protected ConversationMessageMapper conversationMessageMapper;

    @Autowired
    protected AiCallLogMapper aiCallLogMapper;

    // Phase 3：集成测试中统一 Mock Qdrant，避免依赖真实服务；真实 Qdrant 行为由 QdrantServiceTest 覆盖
    @MockitoBean
    protected QdrantService qdrantService;

    @BeforeEach
    void cleanDatabase() {
        aiCallLogMapper.deleteAll();
        conversationMessageMapper.deleteAll();
        conversationMapper.deleteAll();
        chunkMapper.deleteAll();
        documentMapper.deleteAll();
        knowledgeBaseMapper.deleteAll();
        userMapper.deleteAll();
    }

    protected String register(String username) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("username", username, "password", "secret123"))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode node = objectMapper.readTree(result.getResponse().getContentAsString());
        return node.path("data").path("token").asText();
    }

    protected Long createKnowledgeBase(String token, String name) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/knowledge-bases")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", name))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode node = objectMapper.readTree(result.getResponse().getContentAsString());
        return node.path("data").path("id").asLong();
    }
}
