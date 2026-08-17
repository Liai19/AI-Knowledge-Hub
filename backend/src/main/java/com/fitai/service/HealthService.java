package com.fitai.service;

import com.fitai.ai.embedding.EmbeddingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 系统健康检查：
 * - database：MySQL 执行 SELECT 1
 * - redis：Redis PING
 * - vectorStore：Qdrant /readyz
 * - ai：环境变量是否已配置（不发起真实调用）
 *
 * 任一依赖不可用只影响对应状态值，不影响服务本身启动。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class HealthService {

    private final JdbcTemplate jdbcTemplate;
    private final StringRedisTemplate stringRedisTemplate;
    private final EmbeddingService embeddingService;

    @Value("${qdrant.url}")
    private String qdrantUrl;

    @Value("${ai.api-key}")
    private String aiApiKey;

    @Value("${ai.model}")
    private String aiModel;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(2))
            .build();

    public Map<String, String> getHealth() {
        Map<String, String> health = new LinkedHashMap<>();
        health.put("status", "UP");
        health.put("database", checkDatabase());
        health.put("redis", checkRedis());
        String qdrantStatus = checkQdrant();
        health.put("vectorStore", qdrantStatus);
        health.put("qdrant", qdrantStatus);
        health.put("embedding", checkEmbedding());
        health.put("ai", isAiConfigured() ? "CONFIGURED" : "NOT_CONFIGURED");
        return health;
    }

    /**
     * Embedding 状态：未配置返回 NOT_CONFIGURED；配置后通过一次真实维度探测验证连通性，
     * 成功返回 UP，失败返回 DOWN（结果会被 EmbeddingService 缓存，重复检查不会反复调用 API）。
     */
    private String checkEmbedding() {
        if (!embeddingService.isConfigured()) {
            return "NOT_CONFIGURED";
        }
        try {
            return embeddingService.getDimension() > 0 ? "UP" : "DOWN";
        } catch (Exception e) {
            log.warn("Health check: embedding DOWN - {}", e.getMessage());
            return "DOWN";
        }
    }

    private String checkDatabase() {
        try {
            Integer one = jdbcTemplate.queryForObject("SELECT 1", Integer.class);
            return Integer.valueOf(1).equals(one) ? "UP" : "DOWN";
        } catch (Exception e) {
            log.warn("Health check: database DOWN - {}", e.getMessage());
            return "DOWN";
        }
    }

    private String checkRedis() {
        try {
            if (stringRedisTemplate.getConnectionFactory() == null) {
                return "DOWN";
            }
            String pong = stringRedisTemplate.getConnectionFactory().getConnection().ping();
            return "PONG".equalsIgnoreCase(pong) ? "UP" : "DOWN";
        } catch (Exception e) {
            log.warn("Health check: redis DOWN - {}", e.getMessage());
            return "DOWN";
        }
    }

    private String checkQdrant() {
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(qdrantUrl + "/readyz"))
                    .timeout(Duration.ofSeconds(2))
                    .GET()
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            // Qdrant /readyz 返回 HTTP 200 且响应文本包含 "ready" 即为健康
            return response.statusCode() == 200 && response.body().contains("ready") ? "UP" : "DOWN";
        } catch (Exception e) {
            log.warn("Health check: vectorStore DOWN - {}", e.getMessage());
            return "DOWN";
        }
    }

    private boolean isAiConfigured() {
        return notBlank(aiApiKey) && notBlank(aiModel);
    }

    private boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }
}
