package com.fitai.service;

import com.fitai.ai.embedding.EmbeddingService;
import com.fitai.dto.SearchRequest;
import com.fitai.vector.QdrantHit;
import com.fitai.vector.QdrantService;
import com.fitai.vo.SearchResponseVO;
import com.fitai.vo.VectorSearchResultVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * 向量检索：先做知识库归属校验，再 Query Embedding → Qdrant 过滤搜索 → 阈值过滤 → Top K。
 */
@Service
@RequiredArgsConstructor
public class SearchService {

    private final KnowledgeBaseService knowledgeBaseService;
    private final EmbeddingService embeddingService;
    private final QdrantService qdrantService;

    public SearchResponseVO search(SearchRequest request) {
        // 权限前置校验：当前用户必须拥有该知识库，否则 403，不进入 Qdrant
        knowledgeBaseService.requireOwned(request.getKnowledgeBaseId());

        List<Float> vector = embeddingService.embedText(request.getQuery());
        qdrantService.ensureCollection();
        List<QdrantHit> hits = qdrantService.search(
                vector, request.getKnowledgeBaseId(), request.getTopK());

        List<VectorSearchResultVO> results = hits.stream()
                .filter(hit -> hit.score() >= request.getScoreThreshold())
                .map(this::toVO)
                .toList();
        return SearchResponseVO.builder()
                .query(request.getQuery())
                .results(results)
                .build();
    }

    private VectorSearchResultVO toVO(QdrantHit hit) {
        Map<String, Object> payload = hit.payload();
        return VectorSearchResultVO.builder()
                .chunkId(hit.id())
                .documentId(asLong(payload.get("documentId")))
                .documentName(asString(payload.get("documentName")))
                .knowledgeBaseId(asLong(payload.get("knowledgeBaseId")))
                .chunkIndex(asInt(payload.get("chunkIndex")))
                .pageNumber(asInt(payload.get("pageNumber")))
                .content(asString(payload.get("content")))
                .fileType(asString(payload.get("fileType")))
                .score(hit.score())
                .build();
    }

    private Long asLong(Object value) {
        return value == null ? null : ((Number) value).longValue();
    }

    private Integer asInt(Object value) {
        return value == null ? null : ((Number) value).intValue();
    }

    private String asString(Object value) {
        return value == null ? null : value.toString();
    }
}
