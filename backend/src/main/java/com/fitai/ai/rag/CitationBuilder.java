package com.fitai.ai.rag;

import com.fitai.vo.CitationVO;
import com.fitai.vo.VectorSearchResultVO;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 引用来源完全由后端根据 Qdrant 检索结果生成，绝不解析 LLM 输出中的“第几页”。
 */
@Component
@RequiredArgsConstructor
public class CitationBuilder {

    private final ObjectMapper objectMapper;

    public List<CitationVO> build(List<VectorSearchResultVO> results, int maxChunks) {
        return results.stream()
                .limit(maxChunks)
                .map(r -> CitationVO.builder()
                        .documentId(r.getDocumentId())
                        .documentName(r.getDocumentName())
                        .pageNumber(r.getPageNumber())
                        .chunkId(r.getChunkId())
                        .chunkIndex(r.getChunkIndex())
                        .score(r.getScore())
                        .build())
                .toList();
    }

    /**
     * 从 search_knowledge_base 工具的返回 JSON 中解析引用（用于 Agent 场景）。
     */
    public List<CitationVO> fromSearchToolResult(String resultJson) {
        List<CitationVO> citations = new java.util.ArrayList<>();
        try {
            JsonNode node = objectMapper.readTree(resultJson);
            for (JsonNode item : node.path("results")) {
                citations.add(CitationVO.builder()
                        .documentId(item.path("documentId").isNull() ? null : item.path("documentId").asLong())
                        .documentName(item.path("documentName").asText(null))
                        .pageNumber(item.path("pageNumber").isNull() ? null : item.path("pageNumber").asInt())
                        .chunkId(item.path("chunkId").asText(null))
                        .chunkIndex(item.path("chunkIndex").isNull() ? null : item.path("chunkIndex").asInt())
                        .score(item.path("score").isNull() ? null : item.path("score").asDouble())
                        .build());
            }
        } catch (Exception e) {
            throw new IllegalArgumentException("解析检索引用失败", e);
        }
        return citations;
    }
}
