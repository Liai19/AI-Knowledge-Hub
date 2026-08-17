package com.fitai.vo;

import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
public class DashboardStatsVO {

    private Integer knowledgeBaseCount;
    private Integer documentCount;
    private Integer chunkCount;
    private Integer indexedChunks;
    private Integer pendingChunks;
    private Integer failedChunks;
    private List<DocumentVO> recentDocuments;
}
