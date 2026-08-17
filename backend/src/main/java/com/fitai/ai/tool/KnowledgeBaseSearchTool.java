package com.fitai.ai.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitai.ai.embedding.EmbeddingService;
import com.fitai.config.RagProperties;
import com.fitai.service.KnowledgeBaseService;
import com.fitai.vector.QdrantHit;
import com.fitai.vector.QdrantService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Tool: search_knowledge_base —— 真实 Embedding + Qdrant 向量检索。
 * 执行前再次做知识库归属校验，杜绝跨用户检索。
 */
@Component
@RequiredArgsConstructor
public class KnowledgeBaseSearchTool implements ToolExecutor {

    private final KnowledgeBaseService knowledgeBaseService;
    private final EmbeddingService embeddingService;
    private final QdrantService qdrantService;
    private final RagProperties ragProperties;
    private final ObjectMapper objectMapper;

    @Override
    public ToolDefinition definition() {
        return ToolDefinition.builder()
                .name("search_knowledge_base")
                .description("当用户询问当前知识库中的具体内容、制度、条款或文档内容时使用。"
                        + "通过向量检索知识库，返回相关 Chunk、文档名称、页码与相似度。")
                .parameters(Map.of(
                        "type", "object",
                        "properties", Map.of(
                                "knowledgeBaseId", Map.of("type", "integer", "description", "知识库 ID（必填）"),
                                "query", Map.of("type", "string", "description", "要检索的问题或关键词"),
                                "topK", Map.of("type", "integer", "description", "返回条数，1-20，默认 5")),
                        "required", List.of("knowledgeBaseId", "query")))
                .build();
    }

    @Override
    public ToolResult execute(String argumentsJson, Long userId) {
        JsonNode args = ToolArgs.parse(argumentsJson);
        Long knowledgeBaseId = ToolArgs.requireLong(args, "knowledgeBaseId");
        String query = ToolArgs.requireString(args, "query");
        int topK = ToolArgs.optionalInt(args, "topK", ragProperties.getTopK(), 1, 20);

        // Tool 内部再次校验归属：非本人知识库直接拒绝
        knowledgeBaseService.requireOwned(knowledgeBaseId);

        List<Float> vector = embeddingService.embedText(query);
        qdrantService.ensureCollection();
        List<QdrantHit> hits = qdrantService.search(vector, knowledgeBaseId, topK);

        List<Map<String, Object>> results = new ArrayList<>();
        for (QdrantHit hit : hits) {
            if (hit.score() < ragProperties.getScoreThreshold()) {
                continue;
            }
            Map<String, Object> payload = hit.payload();
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("chunkId", hit.id());
            item.put("documentId", payload.get("documentId"));
            item.put("documentName", payload.get("documentName"));
            item.put("knowledgeBaseId", payload.get("knowledgeBaseId"));
            item.put("chunkIndex", payload.get("chunkIndex"));
            item.put("pageNumber", payload.get("pageNumber"));
            item.put("content", payload.get("content"));
            item.put("fileType", payload.get("fileType"));
            item.put("score", hit.score());
            results.add(item);
        }

        Map<String, Object> output = new LinkedHashMap<>();
        output.put("knowledgeBaseId", knowledgeBaseId);
        output.put("query", query);
        output.put("count", results.size());
        output.put("results", results);
        try {
            return ToolResult.ok(definition().getName(), objectMapper.writeValueAsString(output));
        } catch (Exception e) {
            return ToolResult.error(definition().getName(), "序列化检索结果失败");
        }
    }
}
