package com.fitai.entity;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class AiCallLog {

    private Long id;
    private Long userId;
    private Long conversationId;
    private String requestType;
    private Integer toolCount;
    private Integer agentSteps;
    private String workflowIntent;
    private String model;
    private Integer promptTokens;
    private Integer completionTokens;
    private Integer totalTokens;
    private Long latencyMs;
    private Integer success;
    private String errorCode;
    private String errorMessage;
    private LocalDateTime createdAt;
}
