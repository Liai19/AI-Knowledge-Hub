package com.fitai.ai.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitai.entity.KnowledgeBase;
import com.fitai.mapper.DocumentChunkMapper;
import com.fitai.mapper.DocumentMapper;
import com.fitai.service.KnowledgeBaseService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Tool: get_knowledge_base_stats —— 知识库文档 / Chunk / 向量索引统计；执行前校验归属。
 */
@Component
@RequiredArgsConstructor
public class KnowledgeBaseStatsTool implements ToolExecutor {

    private final KnowledgeBaseService knowledgeBaseService;
    private final DocumentMapper documentMapper;
    private final DocumentChunkMapper chunkMapper;
    private final ObjectMapper objectMapper;

    @Override
    public ToolDefinition definition() {
        return ToolDefinition.builder()
                .name("get_knowledge_base_stats")
                .description("当用户询问知识库的统计信息（文档数量、Chunk 数量、已索引 / 待索引 / 失败数量）时使用。"
                        + "参数为知识库 ID。")
                .parameters(Map.of(
                        "type", "object",
                        "properties", Map.of(
                                "knowledgeBaseId", Map.of("type", "integer", "description", "知识库 ID（必填）")),
                        "required", List.of("knowledgeBaseId")))
                .build();
    }

    @Override
    public ToolResult execute(String argumentsJson, Long userId) {
        JsonNode args = ToolArgs.parse(argumentsJson);
        Long knowledgeBaseId = ToolArgs.requireLong(args, "knowledgeBaseId");

        KnowledgeBase knowledgeBase = knowledgeBaseService.requireOwned(knowledgeBaseId);

        Map<String, Object> output = new LinkedHashMap<>();
        output.put("knowledgeBaseId", knowledgeBaseId);
        output.put("knowledgeBaseName", knowledgeBase.getName());
        output.put("documentCount", documentMapper.countByKnowledgeBaseId(knowledgeBaseId));
        output.put("chunkCount", chunkMapper.countByKnowledgeBaseId(knowledgeBaseId));
        output.put("indexedChunkCount", chunkMapper.countByKnowledgeBaseAndVectorStatus(knowledgeBaseId, "INDEXED"));
        output.put("pendingChunkCount", chunkMapper.countByKnowledgeBaseAndVectorStatus(knowledgeBaseId, "PENDING"));
        output.put("failedChunkCount", chunkMapper.countByKnowledgeBaseAndVectorStatus(knowledgeBaseId, "FAILED"));
        try {
            return ToolResult.ok(definition().getName(), objectMapper.writeValueAsString(output));
        } catch (Exception e) {
            return ToolResult.error(definition().getName(), "序列化统计结果失败");
        }
    }
}
