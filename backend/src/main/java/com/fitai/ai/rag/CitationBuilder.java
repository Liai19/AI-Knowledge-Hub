package com.fitai.ai.rag;

import com.fitai.vo.CitationVO;
import com.fitai.vo.VectorSearchResultVO;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 引用来源完全由后端根据 Qdrant 检索结果生成，绝不解析 LLM 输出中的“第几页”。
 */
@Component
public class CitationBuilder {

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
}
