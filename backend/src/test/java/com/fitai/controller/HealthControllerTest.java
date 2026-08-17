package com.fitai.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Phase 0 健康检查测试：不依赖 MySQL / Redis / Qdrant / AI 真实可用，
 * 只验证服务本身可启动、接口可访问、字段结构完整。
 */
@SpringBootTest
@AutoConfigureMockMvc
class HealthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void healthEndpointIsReachableAndComplete() throws Exception {
        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.database").exists())
                .andExpect(jsonPath("$.redis").exists())
                .andExpect(jsonPath("$.vectorStore").exists())
                .andExpect(jsonPath("$.qdrant").exists())
                .andExpect(jsonPath("$.embedding").exists())
                .andExpect(jsonPath("$.ai").exists());
    }

    @Test
    void aiReportsNotConfiguredWhenKeyMissing() throws Exception {
        String key = System.getenv("LLM_API_KEY");
        if (key == null || key.isBlank()) {
            mockMvc.perform(get("/api/health"))
                    .andExpect(jsonPath("$.ai").value("NOT_CONFIGURED"));
        }
    }
}
