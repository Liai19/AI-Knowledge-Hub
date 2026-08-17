package com.fitai.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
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
@Tag(name = "健康检查", description = "系统各组件状态（无需认证）")
public class HealthController {

    private final HealthService healthService;

    @GetMapping
    @Operation(summary = "健康检查", description = "返回数据库 / Redis / Qdrant / Embedding / LLM 状态，不套统一响应包装")
    public Map<String, String> health() {
        return healthService.getHealth();
    }
}
