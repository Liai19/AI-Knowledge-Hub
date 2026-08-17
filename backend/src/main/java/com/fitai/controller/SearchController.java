package com.fitai.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import com.fitai.common.ApiResponse;
import com.fitai.dto.SearchRequest;
import com.fitai.service.SearchService;
import com.fitai.vo.SearchResponseVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@Tag(name = "向量检索", description = "真实 Embedding + Qdrant 相似度检索")
public class SearchController {

    private final SearchService searchService;

    @PostMapping("/search")
    @Operation(summary = "向量相似度检索", description = "Query Embedding → Qdrant（knowledgeBaseId filter）→ 阈值过滤 → Top K")
    public ApiResponse<SearchResponseVO> search(@Valid @RequestBody SearchRequest request) {
        return ApiResponse.ok(searchService.search(request));
    }
}
