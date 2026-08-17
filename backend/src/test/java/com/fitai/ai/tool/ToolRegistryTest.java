package com.fitai.ai.tool;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitai.ai.embedding.EmbeddingService;
import com.fitai.config.RagProperties;
import com.fitai.exception.BusinessException;
import com.fitai.mapper.DocumentChunkMapper;
import com.fitai.mapper.DocumentMapper;
import com.fitai.service.DocumentService;
import com.fitai.service.KnowledgeBaseService;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;

class ToolRegistryTest {

    private ToolRegistry registry() {
        ObjectMapper objectMapper = new ObjectMapper();
        RagProperties ragProperties = new RagProperties();
        KnowledgeBaseSearchTool search = new KnowledgeBaseSearchTool(
                mock(KnowledgeBaseService.class), mock(EmbeddingService.class),
                mock(com.fitai.vector.QdrantService.class), ragProperties, objectMapper);
        DocumentInfoTool document = new DocumentInfoTool(mock(DocumentService.class), objectMapper);
        KnowledgeBaseStatsTool stats = new KnowledgeBaseStatsTool(
                mock(KnowledgeBaseService.class), mock(DocumentMapper.class),
                mock(DocumentChunkMapper.class), objectMapper);
        return new ToolRegistry(List.of(search, document, stats));
    }

    @Test
    void registersThreeToolsWithValidSchemas() {
        ToolRegistry toolRegistry = registry();
        List<ToolDefinition> definitions = toolRegistry.definitions();
        assertEquals(3, definitions.size());
        assertTrue(definitions.stream().anyMatch(d -> d.getName().equals("search_knowledge_base")));
        assertTrue(definitions.stream().anyMatch(d -> d.getName().equals("get_document")));
        assertTrue(definitions.stream().anyMatch(d -> d.getName().equals("get_knowledge_base_stats")));

        for (ToolDefinition definition : definitions) {
            assertFalse(definition.getName().isBlank());
            assertFalse(definition.getDescription().isBlank(), "Tool description 不能为空: " + definition.getName());
            assertTrue(definition.getParameters().containsKey("type"));
            assertTrue(definition.getParameters().containsKey("properties"));
            assertTrue(definition.getParameters().containsKey("required"));
        }
    }

    @Test
    void unknownToolReturnsControlledError() {
        ToolResult result = registry().execute("nonexistent_tool", "{}", 1L);
        assertFalse(result.success());
        assertNotNull(result.errorMessage());
        assertTrue(result.errorMessage().contains("未知工具"));
    }

    @Test
    void invalidArgumentsReturnError() {
        // get_knowledge_base_stats 缺少 knowledgeBaseId
        ToolResult result = registry().execute("get_knowledge_base_stats", "{}", 1L);
        assertFalse(result.success());
        assertTrue(result.errorMessage().contains("knowledgeBaseId"));
    }

    @Test
    void toolPermissionDeniedIsControlledError() {
        KnowledgeBaseService knowledgeBaseService = mock(KnowledgeBaseService.class);
        doThrow(new BusinessException(40301, "无权访问该知识库"))
                .when(knowledgeBaseService).requireOwned(999L);
        KnowledgeBaseSearchTool search = new KnowledgeBaseSearchTool(
                knowledgeBaseService, mock(EmbeddingService.class),
                mock(com.fitai.vector.QdrantService.class), new RagProperties(), new ObjectMapper());
        ToolRegistry toolRegistry = new ToolRegistry(List.of(search));

        ToolResult result = toolRegistry.execute(
                "search_knowledge_base",
                "{\"knowledgeBaseId\":999,\"query\":\"年假\"}",
                1L);
        assertFalse(result.success());
        assertTrue(result.errorMessage().contains("无权访问"));
    }
}
