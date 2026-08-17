package com.fitai.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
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
@Tag(name = "AI 对话", description = "RAG / 普通对话 / 智能工具 / 智能 Agent 四种模式")
public class ChatController {

    private final RagService ragService;
    private final ToolChatService toolChatService;
    private final WorkflowService workflowService;

    @PostMapping("/chat")
    @Operation(summary = "AI 对话", description = "mode=rag 知识库问答；plain 普通对话；tool 智能工具；agent 智能 Agent（Workflow 意图分类 + 动态决策）")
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
