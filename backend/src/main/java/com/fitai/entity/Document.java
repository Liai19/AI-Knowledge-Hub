package com.fitai.entity;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class Document {

    private Long id;
    private Long knowledgeBaseId;
    private Long ownerId;
    private String originalName;
    private String storedName;
    private String filePath;
    private String fileType;
    private Long fileSize;
    private String status;
    private Integer chunkCount;
    private String errorMessage;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
