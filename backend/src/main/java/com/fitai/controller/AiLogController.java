package com.fitai.controller;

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
public class AiLogController {

    private final AiCallLogMapper aiCallLogMapper;

    @GetMapping("/ai-logs")
    public ApiResponse<List<AiLogVO>> logs(@RequestParam(defaultValue = "50") int limit) {
        int safeLimit = Math.min(Math.max(limit, 1), 200);
        return ApiResponse.ok(aiCallLogMapper.findRecentLogs(safeLimit));
    }
}
