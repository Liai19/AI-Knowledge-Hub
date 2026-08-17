package com.fitai.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class KnowledgeBaseUpdateRequest {

    @NotBlank(message = "知识库名称不能为空")
    @Size(min = 1, max = 100, message = "知识库名称长度需在 1-100 之间")
    private String name;

    @Size(max = 500, message = "知识库描述长度不能超过 500")
    private String description;

    @NotNull(message = "知识库状态不能为空")
    private Integer status;
}
