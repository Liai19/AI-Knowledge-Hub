package com.fitai.entity;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class DocumentChunk {

    private Long id;
    private String chunkId;
    private Long documentId;
    private Long knowledgeBaseId;
    private String content;
    private Integer chunkIndex;
    private Integer pageNumber;
    private String vectorStatus;
    private String vectorError;
    private LocalDateTime vectorUpdatedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
