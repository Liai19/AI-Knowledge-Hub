package com.fitai.controller;

import com.fitai.common.ApiResponse;
import com.fitai.dto.KnowledgeBaseCreateRequest;
import com.fitai.dto.KnowledgeBaseUpdateRequest;
import com.fitai.service.KnowledgeBaseService;
import com.fitai.vo.KnowledgeBaseVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/knowledge-bases")
@RequiredArgsConstructor
public class KnowledgeBaseController {

    private final KnowledgeBaseService knowledgeBaseService;

    @PostMapping
    public ApiResponse<KnowledgeBaseVO> create(@Valid @RequestBody KnowledgeBaseCreateRequest request) {
        return ApiResponse.ok(knowledgeBaseService.create(request));
    }

    @GetMapping
    public ApiResponse<List<KnowledgeBaseVO>> list() {
        return ApiResponse.ok(knowledgeBaseService.list());
    }

    @GetMapping("/{id}")
    public ApiResponse<KnowledgeBaseVO> get(@PathVariable Long id) {
        return ApiResponse.ok(knowledgeBaseService.get(id));
    }

    @PutMapping("/{id}")
    public ApiResponse<KnowledgeBaseVO> update(@PathVariable Long id,
                                               @Valid @RequestBody KnowledgeBaseUpdateRequest request) {
        return ApiResponse.ok(knowledgeBaseService.update(id, request));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        knowledgeBaseService.delete(id);
        return ApiResponse.ok();
    }
}
