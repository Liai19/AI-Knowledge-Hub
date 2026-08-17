package com.fitai.vo;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class CitationVO {

    private Long documentId;
    private String documentName;
    private Integer pageNumber;
    private String chunkId;
    private Integer chunkIndex;
    private Double score;
}
