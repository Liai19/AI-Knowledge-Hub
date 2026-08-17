package com.fitai.cache;

import com.fitai.ai.llm.LlmChatResult;
import com.fitai.ai.llm.LlmService;
import com.fitai.support.BaseIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class RedisCacheIntegrationTest extends BaseIntegrationTest {

    @Autowired
    private StringRedisTemplate redisTemplate;

    @MockitoBean
    private LlmService llmService;

    @Test
    void userProfileCacheMissHitAndInvalidate() throws Exception {
        String token = register("cacheuser1");
        var meResult = mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        long userId = objectMapper.readTree(meResult.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        String key = "user:profile:" + userId;
        assertNotNull(redisTemplate.opsForValue().get(key), "首次 /me 后应写入缓存");
        Long ttl = redisTemplate.getExpire(key, TimeUnit.SECONDS);
        assertTrue(ttl != null && ttl > 0 && ttl <= 1800, "用户缓存 TTL 应在 (0, 1800] 区间，实际=" + ttl);

        // 第二次命中缓存
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value("cacheuser1"));

        // 登出后失效
        mockMvc.perform(post("/api/auth/logout").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        assertNull(redisTemplate.opsForValue().get(key), "登出后用户缓存应被删除");
    }

    @Test
    void conversationMessagesCacheMissHitAndInvalidate() throws Exception {
        String token = register("cacheuser2");
        Long kbId = createKnowledgeBase(token, "缓存库");
        byte[] content = Files.readAllBytes(Path.of("..", "docs", "demo.txt").toAbsolutePath().normalize());
        MockMultipartFile file = new MockMultipartFile("file", "demo.txt", "text/plain", content);
        mockMvc.perform(multipart("/api/knowledge-bases/{kbId}/documents", kbId)
                        .file(file)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        when(llmService.chat(anyList())).thenReturn(new LlmChatResult("你好！", 5, 5, 10));

        var chatResult = mockMvc.perform(post("/api/chat")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of(
                                "message", "你好",
                                "mode", "plain"))))
                .andExpect(status().isOk())
                .andReturn();
        long conversationId = objectMapper.readTree(chatResult.getResponse().getContentAsString())
                .path("data").path("conversationId").asLong();

        // miss → 写入缓存
        mockMvc.perform(get("/api/conversations/{id}/messages", conversationId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2));
        String key = "conversation:messages:" + conversationId;
        assertNotNull(redisTemplate.opsForValue().get(key), "消息列表应写入缓存");
        Long ttl = redisTemplate.getExpire(key, TimeUnit.SECONDS);
        assertTrue(ttl != null && ttl > 0 && ttl <= 600, "会话消息缓存 TTL 应在 (0, 600] 区间，实际=" + ttl);

        // 再发一条消息 → 缓存失效
        mockMvc.perform(post("/api/chat")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of(
                                "conversationId", conversationId,
                                "message", "再聊一句",
                                "mode", "plain"))))
                .andExpect(status().isOk());
        assertNull(redisTemplate.opsForValue().get(key), "新消息写入后会话消息缓存应失效");
    }
}
