package com.fitai.controller;

import com.fitai.ai.embedding.EmbeddingService;
import com.fitai.support.BaseIntegrationTest;
import com.fitai.vector.QdrantHit;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SearchFlowIntegrationTest extends BaseIntegrationTest {

    @MockitoBean
    private EmbeddingService embeddingService;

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

    private String searchBody(Long knowledgeBaseId, String query, int topK, double threshold) throws Exception {
        return objectMapper.writeValueAsString(Map.of(
                "knowledgeBaseId", knowledgeBaseId,
                "query", query,
                "topK", topK,
                "scoreThreshold", threshold));
    }

    @Test
    void searchReturnsRelevantChunks() throws Exception {
        String token = register("searchuser1");
        Long kbId = createKnowledgeBase(token, "搜索库");
        when(embeddingService.embedText("公司的年假怎么计算？")).thenReturn(List.of(0.1f, 0.2f, 0.3f));
        when(qdrantService.search(anyList(), eq(kbId), anyInt()))
                .thenReturn(List.of(new QdrantHit("chunk-uuid", 0.86, payload(kbId))));

        mockMvc.perform(post("/api/search")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content(searchBody(kbId, "公司的年假怎么计算？", 5, 0.6)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.results.length()").value(1))
                .andExpect(jsonPath("$.data.results[0].documentName").value("员工手册.pdf"))
                .andExpect(jsonPath("$.data.results[0].pageNumber").value(2))
                .andExpect(jsonPath("$.data.results[0].score").value(0.86));
    }

    @Test
    void scoreThresholdFiltersResults() throws Exception {
        String token = register("searchuser2");
        Long kbId = createKnowledgeBase(token, "搜索库");
        when(embeddingService.embedText(any())).thenReturn(List.of(0.1f, 0.2f, 0.3f));
        when(qdrantService.search(anyList(), eq(kbId), anyInt()))
                .thenReturn(List.of(
                        new QdrantHit("a", 0.86, payload(kbId)),
                        new QdrantHit("b", 0.45, payload(kbId))));

        mockMvc.perform(post("/api/search")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content(searchBody(kbId, "年假", 5, 0.6)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.results.length()").value(1))
                .andExpect(jsonPath("$.data.results[0].chunkId").value("a"));
    }

    @Test
    void noResultsReturnsEmptyArray() throws Exception {
        String token = register("searchuser3");
        Long kbId = createKnowledgeBase(token, "搜索库");
        when(embeddingService.embedText(any())).thenReturn(List.of(0.1f, 0.2f, 0.3f));
        when(qdrantService.search(anyList(), eq(kbId), anyInt())).thenReturn(List.of());

        mockMvc.perform(post("/api/search")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content(searchBody(kbId, "不存在的主题", 5, 0.6)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.results.length()").value(0));
    }

    @Test
    void invalidParametersAreRejected() throws Exception {
        String token = register("searchuser4");
        Long kbId = createKnowledgeBase(token, "搜索库");

        // topK 超限
        mockMvc.perform(post("/api/search")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content(searchBody(kbId, "年假", 21, 0.6)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001));

        // 空查询
        mockMvc.perform(post("/api/search")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content(searchBody(kbId, "  ", 5, 0.6)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001));
    }

    @Test
    void crossUserSearchIsForbidden() throws Exception {
        String tokenA = register("searchuser_a");
        String tokenB = register("searchuser_b");
        Long kbId = createKnowledgeBase(tokenA, "A 的私有库");

        mockMvc.perform(post("/api/search")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType("application/json")
                        .content(searchBody(kbId, "年假", 5, 0.6)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(40301));
    }

    @Test
    void unauthenticatedSearchReturns401() throws Exception {
        mockMvc.perform(post("/api/search")
                        .contentType("application/json")
                        .content("{\"knowledgeBaseId\":1,\"query\":\"年假\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(40101));
    }
}
