package com.fitai.vo;

import com.fitai.entity.DocumentChunk;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Builder
public class DocumentChunkVO {

    private Long id;
    private String chunkId;
    private Long documentId;
    private Long knowledgeBaseId;
    private Integer chunkIndex;
    private String content;
    private Integer pageNumber;
    private LocalDateTime createdAt;

    public static DocumentChunkVO from(DocumentChunk chunk) {
        return DocumentChunkVO.builder()
                .id(chunk.getId())
                .chunkId(chunk.getChunkId())
                .documentId(chunk.getDocumentId())
                .knowledgeBaseId(chunk.getKnowledgeBaseId())
                .chunkIndex(chunk.getChunkIndex())
                .content(chunk.getContent())
                .pageNumber(chunk.getPageNumber())
                .createdAt(chunk.getCreatedAt())
                .build();
    }
}
