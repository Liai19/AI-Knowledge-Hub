package com.fitai.entity;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class KnowledgeBase {

    private Long id;
    private String name;
    private String description;
    private Long ownerId;
    private Integer status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
