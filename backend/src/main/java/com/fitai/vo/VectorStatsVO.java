package com.fitai.vo;

import lombok.Data;

/**
 * 文档向量化统计。注意：该 VO 由 MyBatis 结果映射，不要使用 @Builder（避免构造器自动映射）。
 */
@Data
public class VectorStatsVO {

    private Integer total;
    private Integer indexed;
    private Integer pending;
    private Integer failed;
}
