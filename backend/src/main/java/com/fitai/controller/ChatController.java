package com.fitai.controller;

import com.fitai.ai.rag.RagService;
import com.fitai.ai.tool.ToolChatService;
import com.fitai.ai.workflow.WorkflowService;
import com.fitai.common.ApiResponse;
import com.fitai.dto.ChatRequest;
import com.fitai.vo.ChatResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class ChatController {

    private final RagService ragService;
    private final ToolChatService toolChatService;
    private final WorkflowService workflowService;

    @PostMapping("/chat")
    public ApiResponse<ChatResponse> chat(@Valid @RequestBody ChatRequest request) {
        if ("tool".equalsIgnoreCase(request.getMode())) {
            return ApiResponse.ok(toolChatService.toolChat(request));
        }
        if ("agent".equalsIgnoreCase(request.getMode())) {
            return ApiResponse.ok(workflowService.workflowChat(request));
        }
        return ApiResponse.ok(ragService.chat(request));
    }
}
