package com.fitai.service;

import com.fitai.mapper.DocumentChunkMapper;
import com.fitai.mapper.DocumentMapper;
import com.fitai.mapper.KnowledgeBaseMapper;
import com.fitai.security.SecurityUtils;
import com.fitai.vo.DashboardStatsVO;
import com.fitai.vo.DocumentVO;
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
                .recentDocuments(documentMapper.findRecentByOwnerId(userId, 5).stream()
                        .map(DocumentVO::from)
                        .toList())
                .build();
    }
}
