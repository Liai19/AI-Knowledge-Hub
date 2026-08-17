package com.fitai.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ChatRequest {

    private Long conversationId;

    private Long knowledgeBaseId;

    @NotBlank(message = "消息内容不能为空")
    @Size(max = 4000, message = "消息内容过长")
    private String message;

    /** rag：知识库问答；plain：普通对话 */
    private String mode = "rag";
}
