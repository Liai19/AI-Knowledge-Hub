package com.fitai.ai.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitai.service.DocumentService;
import com.fitai.vo.DocumentVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Tool: get_document —— 返回文档元数据与向量索引状态；执行前校验文档归属。
 */
@Component
@RequiredArgsConstructor
public class DocumentInfoTool implements ToolExecutor {

    private final DocumentService documentService;
    private final ObjectMapper objectMapper;

    @Override
    public ToolDefinition definition() {
        return ToolDefinition.builder()
                .name("get_document")
                .description("当用户询问某个文档的详细信息（文件名、类型、大小、处理状态、Chunk 数量、"
                        + "向量索引状态、上传时间）时使用。参数为文档 ID。")
                .parameters(Map.of(
                        "type", "object",
                        "properties", Map.of(
                                "documentId", Map.of("type", "integer", "description", "文档 ID（必填）")),
                        "required", List.of("documentId")))
                .build();
    }

    @Override
    public ToolResult execute(String argumentsJson, Long userId) {
        JsonNode args = ToolArgs.parse(argumentsJson);
        Long documentId = ToolArgs.requireLong(args, "documentId");

        // 归属校验：文档必须属于当前用户
        DocumentVO document = documentService.get(documentId);

        Map<String, Object> output = new LinkedHashMap<>();
        output.put("documentId", document.getId());
        output.put("documentName", document.getOriginalName());
        output.put("fileType", document.getFileType());
        output.put("fileSize", document.getFileSize());
        output.put("status", document.getStatus());
        output.put("chunkCount", document.getChunkCount());
        output.put("createdAt", document.getCreatedAt());
        if (document.getVectorStats() != null) {
            output.put("vectorStatus", Map.of(
                    "total", document.getVectorStats().getTotal(),
                    "indexed", document.getVectorStats().getIndexed(),
                    "pending", document.getVectorStats().getPending(),
                    "failed", document.getVectorStats().getFailed()));
        }
        try {
            return ToolResult.ok(definition().getName(), objectMapper.writeValueAsString(output));
        } catch (Exception e) {
            return ToolResult.error(definition().getName(), "序列化文档信息失败");
        }
    }
}
