package com.fitai.controller;

import com.fitai.common.ApiResponse;
import com.fitai.service.DashboardService;
import com.fitai.vo.DashboardStatsVO;
import com.fitai.vo.DashboardAiStatsVO;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/dashboard")
@RequiredArgsConstructor
public class DashboardController {

    private final DashboardService dashboardService;

    @GetMapping("/stats")
    public ApiResponse<DashboardStatsVO> stats() {
        return ApiResponse.ok(dashboardService.stats());
    }

    @GetMapping("/ai-stats")
    public ApiResponse<DashboardAiStatsVO> aiStats() {
        return ApiResponse.ok(dashboardService.aiStats());
    }
}
