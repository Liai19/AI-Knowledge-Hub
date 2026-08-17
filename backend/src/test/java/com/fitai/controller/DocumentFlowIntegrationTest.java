package com.fitai.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fitai.support.BaseIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class DocumentFlowIntegrationTest extends BaseIntegrationTest {

    private byte[] demoFile(String name) throws Exception {
        Path path = Path.of("..", "docs", name).toAbsolutePath().normalize();
        if (!Files.exists(path)) {
            throw new IllegalStateException("测试素材不存在: " + path);
        }
        return Files.readAllBytes(path);
    }

    private JsonNode upload(String token, Long knowledgeBaseId, MockMultipartFile file) throws Exception {
        var result = mockMvc.perform(multipart("/api/knowledge-bases/{kbId}/documents", knowledgeBaseId)
                        .file(file)
                        .header("Authorization", "Bearer " + token))
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    @Test
    void uploadTxtSucceeds() throws Exception {
        String token = register("docowner1");
        Long kbId = createKnowledgeBase(token, "测试库");
        MockMultipartFile file = new MockMultipartFile(
                "file", "demo.txt", "text/plain", demoFile("demo.txt"));

        JsonNode data = upload(token, kbId, file).path("data");
        assertEquals("READY", data.path("status").asText());
        assertEquals("TXT", data.path("fileType").asText());
        assertTrue(data.path("chunkCount").asInt() > 0);

        long documentId = data.path("id").asLong();
        mockMvc.perform(get("/api/documents/{id}/chunks", documentId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(data.path("chunkCount").asInt()))
                .andExpect(jsonPath("$.data[0].chunkIndex").value(0));
    }

    @Test
    void uploadMarkdownSucceeds() throws Exception {
        String token = register("docowner2");
        Long kbId = createKnowledgeBase(token, "测试库");
        MockMultipartFile file = new MockMultipartFile(
                "file", "demo.md", "text/markdown", demoFile("demo.md"));

        JsonNode data = upload(token, kbId, file).path("data");
        assertEquals("READY", data.path("status").asText());
        assertTrue(data.path("chunkCount").asInt() > 0);
    }

    @Test
    void uploadPdfSucceedsWithPageNumbers() throws Exception {
        String token = register("docowner3");
        Long kbId = createKnowledgeBase(token, "测试库");
        MockMultipartFile file = new MockMultipartFile(
                "file", "demo.pdf", "application/pdf", demoFile("demo.pdf"));

        JsonNode data = upload(token, kbId, file).path("data");
        assertEquals("READY", data.path("status").asText());
        assertTrue(data.path("chunkCount").asInt() > 0);

        long documentId = data.path("id").asLong();
        var result = mockMvc.perform(get("/api/documents/{id}/chunks", documentId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode chunks = objectMapper.readTree(result.getResponse().getContentAsString()).path("data");

        assertTrue(chunks.size() > 0);
        assertTrue(chunks.get(0).path("pageNumber").asInt() >= 1);
        assertTrue(chunks.toString().contains("年假"), "PDF 第二页内容应包含年假相关文本");
    }

    @Test
    void unsupportedFileTypeIsRejected() throws Exception {
        String token = register("docowner4");
        Long kbId = createKnowledgeBase(token, "测试库");
        MockMultipartFile file = new MockMultipartFile(
                "file", "demo.docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                "hello".getBytes());

        mockMvc.perform(multipart("/api/knowledge-bases/{kbId}/documents", kbId)
                        .file(file)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40004));
    }

    @Test
    void emptyFileIsRejected() throws Exception {
        String token = register("docowner5");
        Long kbId = createKnowledgeBase(token, "测试库");
        MockMultipartFile file = new MockMultipartFile("file", "empty.txt", "text/plain", new byte[0]);

        mockMvc.perform(multipart("/api/knowledge-bases/{kbId}/documents", kbId)
                        .file(file)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40003));
    }

    @Test
    void oversizedFileIsRejected() throws Exception {
        String token = register("docowner6");
        Long kbId = createKnowledgeBase(token, "测试库");
        MockMultipartFile file = new MockMultipartFile(
                "file", "big.txt", "text/plain", new byte[1024 * 1024 + 10]);

        mockMvc.perform(multipart("/api/knowledge-bases/{kbId}/documents", kbId)
                        .file(file)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.code").value(41301));
    }

    @Test
    void invalidPdfHeaderIsRejected() throws Exception {
        String token = register("docowner7");
        Long kbId = createKnowledgeBase(token, "测试库");
        MockMultipartFile file = new MockMultipartFile(
                "file", "fake.pdf", "application/pdf", "this is not a pdf".getBytes());

        mockMvc.perform(multipart("/api/knowledge-bases/{kbId}/documents", kbId)
                        .file(file)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40004));
    }

    @Test
    void corruptPdfIsMarkedFailed() throws Exception {
        String token = register("docowner8");
        Long kbId = createKnowledgeBase(token, "测试库");
        byte[] corrupt = ("%PDF-1.4\n% corrupt content\n" + "x".repeat(1024)).getBytes();
        MockMultipartFile file = new MockMultipartFile(
                "file", "corrupt.pdf", "application/pdf", corrupt);

        JsonNode data = upload(token, kbId, file).path("data");
        assertEquals("FAILED", data.path("status").asText());
        assertFalse(data.path("errorMessage").asText().isBlank());
    }

    @Test
    void deleteDocumentAlsoRemovesChunks() throws Exception {
        String token = register("docowner9");
        Long kbId = createKnowledgeBase(token, "测试库");
        MockMultipartFile file = new MockMultipartFile(
                "file", "demo.txt", "text/plain", demoFile("demo.txt"));
        JsonNode data = upload(token, kbId, file).path("data");
        long documentId = data.path("id").asLong();
        assertTrue(chunkMapper.countByDocumentId(documentId) > 0);

        mockMvc.perform(delete("/api/documents/{id}", documentId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        assertEquals(0, chunkMapper.countByDocumentId(documentId));
        mockMvc.perform(get("/api/documents/{id}", documentId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(40403));
    }

    @Test
    void userBCannotAccessUserADocument() throws Exception {
        String tokenA = register("docuser_a");
        String tokenB = register("docuser_b");
        Long kbId = createKnowledgeBase(tokenA, "A 的库");
        MockMultipartFile file = new MockMultipartFile(
                "file", "demo.txt", "text/plain", demoFile("demo.txt"));
        JsonNode data = upload(tokenA, kbId, file).path("data");
        long documentId = data.path("id").asLong();

        mockMvc.perform(get("/api/documents/{id}", documentId)
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(40302));

        mockMvc.perform(get("/api/documents/{id}/chunks", documentId)
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(40302));

        mockMvc.perform(delete("/api/documents/{id}", documentId)
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(40302));
    }

    @Test
    void chunksOfMissingDocumentReturns404() throws Exception {
        String token = register("docowner10");

        mockMvc.perform(get("/api/documents/999999/chunks")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(40403));
    }
}
