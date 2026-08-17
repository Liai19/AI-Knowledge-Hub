package com.fitai.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 管理员 AI 调用日志（MyBatis 结果映射，不要使用 @Builder）。
 */
@Data
public class AiLogVO {

    private Long id;
    private Long userId;
    private String username;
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
