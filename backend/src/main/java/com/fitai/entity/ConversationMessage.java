package com.fitai.entity;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class ConversationMessage {

    private Long id;
    private Long conversationId;
    private String role;
    private String content;
    private String metadata;
    private LocalDateTime createdAt;
}
