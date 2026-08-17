package com.fitai.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fitai.ai.embedding.EmbeddingService;
import com.fitai.entity.DocumentChunk;
import com.fitai.exception.BusinessException;
import com.fitai.support.BaseIntegrationTest;
import com.fitai.vector.QdrantService;
import com.fitai.vector.VectorPoint;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 文档向量化索引流程集成测试（H2 + Mock Embedding / Mock Qdrant）。
 */
class DocumentIndexFlowTest extends BaseIntegrationTest {

    @MockitoBean
    private EmbeddingService embeddingService;

    private AtomicInteger upsertCount;

    private void stubEmbeddingOk() {
        when(embeddingService.embedTexts(anyList())).thenAnswer(invocation -> {
            List<String> inputs = invocation.getArgument(0);
            return inputs.stream().map(text -> List.of(0.1f, 0.2f, 0.3f)).toList();
        });
    }

    private void stubUpsertCounting() {
        upsertCount = new AtomicInteger();
        doAnswer(invocation -> {
            upsertCount.incrementAndGet();
            return null;
        }).when(qdrantService).upsertPoints(anyList());
    }

    private byte[] demoFile(String name) throws Exception {
        return Files.readAllBytes(Path.of("..", "docs", name).toAbsolutePath().normalize());
    }

    private long uploadTxt(String token, Long knowledgeBaseId) throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file", "demo.txt", "text/plain", demoFile("demo.txt"));
        var result = mockMvc.perform(multipart("/api/knowledge-bases/{kbId}/documents", knowledgeBaseId)
                        .file(file)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .path("data").path("id").asLong();
    }

    private long uploadPdf(String token, Long knowledgeBaseId) throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file", "demo.pdf", "application/pdf", demoFile("demo.pdf"));
        var result = mockMvc.perform(multipart("/api/knowledge-bases/{kbId}/documents", knowledgeBaseId)
                        .file(file)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .path("data").path("id").asLong();
    }

    @Test
    void indexFirstTimeIndexesAllChunks() throws Exception {
        String token = register("idxuser1");
        Long kbId = createKnowledgeBase(token, "索引库");
        long documentId = uploadTxt(token, kbId);
        int total = chunkMapper.countByDocumentId(documentId);
        assertTrue(total > 0);
        stubEmbeddingOk();
        stubUpsertCounting();

        mockMvc.perform(post("/api/documents/{id}/index", documentId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.indexed").value(total))
                .andExpect(jsonPath("$.data.skipped").value(0))
                .andExpect(jsonPath("$.data.failed").value(0));

        assertEquals(total, upsertCount.get());
        List<DocumentChunk> chunks = chunkMapper.findByDocumentId(documentId);
        assertEquals(total, chunks.size());
        assertTrue(chunks.stream().allMatch(c -> "INDEXED".equals(c.getVectorStatus())));
        assertTrue(chunks.stream().allMatch(c -> c.getVectorError() == null));
    }

    @Test
    void repeatIndexSkipsAlreadyIndexedChunks() throws Exception {
        String token = register("idxuser2");
        Long kbId = createKnowledgeBase(token, "索引库");
        long documentId = uploadTxt(token, kbId);
        int total = chunkMapper.countByDocumentId(documentId);
        stubEmbeddingOk();
        stubUpsertCounting();

        mockMvc.perform(post("/api/documents/{id}/index", documentId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.data.indexed").value(total));

        mockMvc.perform(post("/api/documents/{id}/index", documentId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.indexed").value(0))
                .andExpect(jsonPath("$.data.skipped").value(total))
                .andExpect(jsonPath("$.data.failed").value(0));

        assertEquals(total, upsertCount.get(), "重复索引不应再次 upsert");
    }

    @Test
    void reindexDeletesOldPointsAndReIndexes() throws Exception {
        String token = register("idxuser3");
        Long kbId = createKnowledgeBase(token, "索引库");
        long documentId = uploadTxt(token, kbId);
        int total = chunkMapper.countByDocumentId(documentId);
        stubEmbeddingOk();
        stubUpsertCounting();

        mockMvc.perform(post("/api/documents/{id}/index", documentId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.data.indexed").value(total));
        assertEquals(total, upsertCount.get());

        mockMvc.perform(post("/api/documents/{id}/reindex", documentId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.indexed").value(total))
                .andExpect(jsonPath("$.data.skipped").value(0));

        verify(qdrantService).deleteByDocumentId(documentId);
        assertEquals(total * 2, upsertCount.get(), "重新索引应再次 upsert");
        assertTrue(chunkMapper.findByDocumentId(documentId).stream()
                .allMatch(c -> "INDEXED".equals(c.getVectorStatus())));
    }

    @Test
    void partialFailureMarksFailedChunks() throws Exception {
        String token = register("idxuser4");
        Long kbId = createKnowledgeBase(token, "索引库");
        long documentId = uploadPdf(token, kbId);
        int total = chunkMapper.countByDocumentId(documentId);
        assertTrue(total > 1);

        AtomicInteger call = new AtomicInteger();
        when(embeddingService.embedTexts(anyList())).thenAnswer(invocation -> {
            if (call.incrementAndGet() == 2) {
                throw new BusinessException(50202, "模拟 Embedding 失败");
            }
            List<String> inputs = invocation.getArgument(0);
            return inputs.stream().map(text -> List.of(0.1f, 0.2f, 0.3f)).toList();
        });
        stubUpsertCounting();

        mockMvc.perform(post("/api/documents/{id}/index", documentId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.indexed").value(total - 1))
                .andExpect(jsonPath("$.data.failed").value(1))
                .andExpect(jsonPath("$.data.totalChunks").value(total));

        List<DocumentChunk> chunks = chunkMapper.findByDocumentId(documentId);
        assertEquals(total, chunks.size());
        long failed = chunks.stream().filter(c -> "FAILED".equals(c.getVectorStatus())).count();
        assertEquals(1, failed);
        DocumentChunk failedChunk = chunks.stream()
                .filter(c -> "FAILED".equals(c.getVectorStatus()))
                .findFirst()
                .orElseThrow();
        assertNotNull(failedChunk.getVectorError());
    }

    @Test
    void deleteDocumentDeletesQdrantPointsAndChunks() throws Exception {
        String token = register("idxuser5");
        Long kbId = createKnowledgeBase(token, "索引库");
        long documentId = uploadTxt(token, kbId);
        int total = chunkMapper.countByDocumentId(documentId);
        stubEmbeddingOk();
        stubUpsertCounting();
        mockMvc.perform(post("/api/documents/{id}/index", documentId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.data.indexed").value(total));

        mockMvc.perform(delete("/api/documents/{id}", documentId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        verify(qdrantService).deleteByDocumentId(documentId);
        assertEquals(0, chunkMapper.countByDocumentId(documentId));
    }

    @Test
    void indexNonReadyDocumentIsRejected() throws Exception {
        String token = register("idxuser6");
        Long kbId = createKnowledgeBase(token, "索引库");
        MockMultipartFile file = new MockMultipartFile(
                "file", "fake.pdf", "application/pdf", "%PDF-1.4\nbad".getBytes());
        var result = mockMvc.perform(multipart("/api/knowledge-bases/{kbId}/documents", kbId)
                        .file(file)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        long documentId = objectMapper.readTree(result.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        mockMvc.perform(post("/api/documents/{id}/index", documentId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40006));
    }
}
