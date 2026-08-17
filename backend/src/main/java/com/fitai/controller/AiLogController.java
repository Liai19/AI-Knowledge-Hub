package com.fitai.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import com.fitai.common.ApiResponse;
import com.fitai.mapper.AiCallLogMapper;
import com.fitai.vo.AiLogVO;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 管理员 AI 调用日志（/api/admin/** 已由 SecurityConfig 限定 ADMIN 角色）。
 */
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
@Tag(name = "AI 调用日志（管理员）", description = "仅 ADMIN 角色可访问")
public class AiLogController {

    private final AiCallLogMapper aiCallLogMapper;

    @GetMapping("/ai-logs")
    @Operation(summary = "AI 调用日志列表", description = "时间 / 用户 / 模型 / 类型 / Token / 耗时 / 状态")
    public ApiResponse<List<AiLogVO>> logs(@RequestParam(defaultValue = "50") int limit) {
        int safeLimit = Math.min(Math.max(limit, 1), 200);
        return ApiResponse.ok(aiCallLogMapper.findRecentLogs(safeLimit));
    }
}
