package com.fitai.vo;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class IndexResultVO {

    private Long documentId;
    private Integer totalChunks;
    private Integer indexed;
    private Integer skipped;
    private Integer failed;
}
