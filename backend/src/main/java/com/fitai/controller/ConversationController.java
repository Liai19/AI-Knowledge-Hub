package com.fitai.controller;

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
public class ConversationController {

    private final ConversationService conversationService;

    @PostMapping
    public ApiResponse<ConversationVO> create(@Valid @RequestBody ConversationCreateRequest request) {
        return ApiResponse.ok(conversationService.create(request));
    }

    @GetMapping
    public ApiResponse<List<ConversationVO>> list() {
        return ApiResponse.ok(conversationService.list());
    }

    @GetMapping("/{id}")
    public ApiResponse<ConversationVO> get(@PathVariable Long id) {
        return ApiResponse.ok(conversationService.get(id));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        conversationService.delete(id);
        return ApiResponse.ok();
    }

    @GetMapping("/{id}/messages")
    public ApiResponse<List<ConversationMessage>> messages(@PathVariable Long id) {
        return ApiResponse.ok(conversationService.messages(id));
    }
}
