package com.fitai.vo;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class VectorSearchResultVO {

    private String chunkId;
    private Long documentId;
    private String documentName;
    private Long knowledgeBaseId;
    private Integer chunkIndex;
    private Integer pageNumber;
    private String content;
    private String fileType;
    private Double score;
}
