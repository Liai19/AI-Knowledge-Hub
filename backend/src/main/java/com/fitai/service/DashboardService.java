package com.fitai.service;

import com.fitai.mapper.DocumentChunkMapper;
import com.fitai.mapper.DocumentMapper;
import com.fitai.mapper.KnowledgeBaseMapper;
import com.fitai.security.SecurityUtils;
import com.fitai.vo.DashboardStatsVO;
import com.fitai.vo.DocumentVO;
import com.fitai.vo.VectorStatsVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class DashboardService {

    private final KnowledgeBaseMapper knowledgeBaseMapper;
    private final DocumentMapper documentMapper;
    private final DocumentChunkMapper chunkMapper;

    public DashboardStatsVO stats() {
        Long userId = SecurityUtils.requireCurrentUserId();
        return DashboardStatsVO.builder()
                .knowledgeBaseCount(knowledgeBaseMapper.countByOwnerId(userId))
                .documentCount(documentMapper.countByOwnerId(userId))
                .chunkCount(chunkMapper.countByOwnerId(userId))
                .indexedChunks(chunkMapper.countByOwnerAndVectorStatus(userId, "INDEXED"))
                .pendingChunks(chunkMapper.countByOwnerAndVectorStatus(userId, "PENDING"))
                .failedChunks(chunkMapper.countByOwnerAndVectorStatus(userId, "FAILED"))
                .recentDocuments(documentMapper.findRecentByOwnerId(userId, 5).stream()
                        .map(this::toVO)
                        .toList())
                .build();
    }

    private DocumentVO toVO(com.fitai.entity.Document document) {
        DocumentVO vo = DocumentVO.from(document);
        VectorStatsVO stats = chunkMapper.vectorStatsByDocumentId(document.getId());
        if (stats == null) {
            stats = new VectorStatsVO();
        }
        vo.setVectorStats(stats);
        return vo;
    }
}
