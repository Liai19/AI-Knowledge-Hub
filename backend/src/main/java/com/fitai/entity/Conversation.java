package com.fitai.entity;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class Conversation {

    private Long id;
    private Long userId;
    private String title;
    private Long knowledgeBaseId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
