package com.fitai.service;

import com.fitai.mapper.DocumentChunkMapper;
import com.fitai.mapper.DocumentMapper;
import com.fitai.mapper.KnowledgeBaseMapper;
import com.fitai.mapper.AiCallLogMapper;
import com.fitai.security.SecurityUtils;
import com.fitai.vo.DashboardAiStatsVO;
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
    private final AiCallLogMapper aiCallLogMapper;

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

    public DashboardAiStatsVO aiStats() {
        Long userId = SecurityUtils.requireCurrentUserId();
        int total = aiCallLogMapper.countByUserId(userId);
        int success = aiCallLogMapper.countByUserIdAndSuccess(userId, 1);
        double successRate = total == 0 ? 0.0 : (double) success / total;
        Long totalTokens = aiCallLogMapper.sumTotalTokensByUserId(userId);
        Double avgLatency = aiCallLogMapper.avgLatencyByUserId(userId);
        return DashboardAiStatsVO.builder()
                .totalCalls(total)
                .todayCalls(aiCallLogMapper.countTodayByUserId(userId))
                .ragCalls(aiCallLogMapper.countByUserIdAndRequestType(userId, "RAG_CHAT"))
                .successRate(successRate)
                .avgLatencyMs(avgLatency == null ? 0.0 : avgLatency)
                .totalTokens(totalTokens == null ? 0L : totalTokens)
                .build();
    }
}
