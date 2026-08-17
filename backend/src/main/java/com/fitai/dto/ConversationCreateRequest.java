package com.fitai.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ConversationCreateRequest {

    @Size(max = 200, message = "会话标题不能超过 200 字")
    private String title;

    private Long knowledgeBaseId;
}
