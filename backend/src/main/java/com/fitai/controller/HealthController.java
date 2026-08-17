package com.fitai.controller;

import com.fitai.service.HealthService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 健康检查接口：GET /api/health
 * 返回结构（不套统一响应包装，便于运维探测）：
 * { "status": "UP", "database": "UP", "redis": "UP", "vectorStore": "UP", "ai": "CONFIGURED" }
 */
@RestController
@RequestMapping("/api/health")
@RequiredArgsConstructor
public class HealthController {

    private final HealthService healthService;

    @GetMapping
    public Map<String, String> health() {
        return healthService.getHealth();
    }
}
