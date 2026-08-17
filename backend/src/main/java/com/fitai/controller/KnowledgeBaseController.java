package com.fitai.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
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
@Tag(name = "知识库", description = "知识库 CRUD（owner 归属校验）")
public class KnowledgeBaseController {

    private final KnowledgeBaseService knowledgeBaseService;

    @PostMapping
    @Operation(summary = "创建知识库", description = "创建当前用户的知识库，状态默认启用")
    public ApiResponse<KnowledgeBaseVO> create(@Valid @RequestBody KnowledgeBaseCreateRequest request) {
        return ApiResponse.ok(knowledgeBaseService.create(request));
    }

    @GetMapping
    @Operation(summary = "我的知识库列表", description = "仅返回当前用户的知识库（含文档数）")
    public ApiResponse<List<KnowledgeBaseVO>> list() {
        return ApiResponse.ok(knowledgeBaseService.list());
    }

    @GetMapping("/{id}")
    @Operation(summary = "知识库详情", description = "不存在返回 40402，非本人返回 40301")
    public ApiResponse<KnowledgeBaseVO> get(@PathVariable Long id) {
        return ApiResponse.ok(knowledgeBaseService.get(id));
    }

    @PutMapping("/{id}")
    @Operation(summary = "更新知识库", description = "名称 / 描述 / 状态")
    public ApiResponse<KnowledgeBaseVO> update(@PathVariable Long id,
                                               @Valid @RequestBody KnowledgeBaseUpdateRequest request) {
        return ApiResponse.ok(knowledgeBaseService.update(id, request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "删除知识库", description = "级联删除文档与 Chunk")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        knowledgeBaseService.delete(id);
        return ApiResponse.ok();
    }
}
