package com.fitai.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import com.fitai.common.ApiResponse;
import com.fitai.dto.ConversationCreateRequest;
import com.fitai.entity.ConversationMessage;
import com.fitai.service.ConversationService;
import com.fitai.vo.ConversationVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/conversations")
@RequiredArgsConstructor
@Tag(name = "会话", description = "会话 CRUD 与消息查询（owner 归属校验）")
public class ConversationController {

    private final ConversationService conversationService;

    @PostMapping
    @Operation(summary = "创建会话", description = "可指定标题与绑定知识库")
    public ApiResponse<ConversationVO> create(@Valid @RequestBody ConversationCreateRequest request) {
        return ApiResponse.ok(conversationService.create(request));
    }

    @GetMapping
    @Operation(summary = "我的会话列表", description = "按更新时间倒序，含消息数")
    public ApiResponse<List<ConversationVO>> list() {
        return ApiResponse.ok(conversationService.list());
    }

    @GetMapping("/{id}")
    @Operation(summary = "会话详情")
    public ApiResponse<ConversationVO> get(@PathVariable Long id) {
        return ApiResponse.ok(conversationService.get(id));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "删除会话", description = "级联删除消息并失效 Redis 缓存")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        conversationService.delete(id);
        return ApiResponse.ok();
    }

    @GetMapping("/{id}/messages")
    @Operation(summary = "会话消息", description = "最近消息经 Redis 缓存（TTL 10 分钟），owner 校验在后端完成")
    public ApiResponse<List<ConversationMessage>> messages(@PathVariable Long id) {
        return ApiResponse.ok(conversationService.messages(id));
    }
}
