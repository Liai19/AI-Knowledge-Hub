package com.fitai.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class SearchRequest {

    @NotNull(message = "知识库 ID 不能为空")
    private Long knowledgeBaseId;

    @NotBlank(message = "查询内容不能为空")
    private String query;

    @Min(value = 1, message = "topK 必须大于 0")
    @Max(value = 20, message = "topK 不能超过 20")
    private Integer topK = 5;

    @DecimalMin(value = "0.0", message = "scoreThreshold 最小为 0")
    @DecimalMax(value = "1.0", message = "scoreThreshold 最大为 1")
    private Double scoreThreshold = 0.0;
}
