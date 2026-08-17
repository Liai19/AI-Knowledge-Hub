package com.fitai.vo;

import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
public class SearchResponseVO {

    private String query;
    private List<VectorSearchResultVO> results;
}
