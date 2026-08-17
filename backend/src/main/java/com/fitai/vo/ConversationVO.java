package com.fitai.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * MyBatis 结果映射 VO：不要使用 @Builder（避免构造器自动映射）。
 */
@Data
public class ConversationVO {

    private Long id;
    private Long userId;
    private String title;
    private Long knowledgeBaseId;
    private Integer messageCount;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
