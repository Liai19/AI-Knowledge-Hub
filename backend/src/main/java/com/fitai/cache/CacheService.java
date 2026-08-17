package com.fitai.cache;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * Redis Cache Aside 封装：
 * 读取失败 / 写入失败一律降级（记录 warning 并回退数据库），Redis 不可用不影响业务。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CacheService {

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    public <T> Optional<T> get(String key, Class<T> type) {
        try {
            String json = redisTemplate.opsForValue().get(key);
            return json == null ? Optional.empty() : Optional.of(objectMapper.readValue(json, type));
        } catch (Exception e) {
            log.warn("Redis 读取失败，回退数据库: key={}, error={}", key, e.getMessage());
            return Optional.empty();
        }
    }

    public <T> Optional<List<T>> getList(String key, Class<T> elementType) {
        try {
            String json = redisTemplate.opsForValue().get(key);
            if (json == null) {
                return Optional.empty();
            }
            return Optional.of(objectMapper.readValue(
                    json, objectMapper.getTypeFactory().constructCollectionType(List.class, elementType)));
        } catch (Exception e) {
            log.warn("Redis 读取失败，回退数据库: key={}, error={}", key, e.getMessage());
            return Optional.empty();
        }
    }

    public void put(String key, Object value, long ttlSeconds) {
        try {
            redisTemplate.opsForValue().set(key, objectMapper.writeValueAsString(value), Duration.ofSeconds(ttlSeconds));
        } catch (Exception e) {
            log.warn("Redis 写入失败: key={}, error={}", key, e.getMessage());
        }
    }

    public void evict(String key) {
        try {
            redisTemplate.delete(key);
        } catch (Exception e) {
            log.warn("Redis 删除失败: key={}, error={}", key, e.getMessage());
        }
    }

    public String userProfileKey(Long userId) {
        return "user:profile:" + userId;
    }

    public String conversationMessagesKey(Long conversationId) {
        return "conversation:messages:" + conversationId;
    }

    public void evictUserProfile(Long userId) {
        evict(userProfileKey(userId));
    }

    public void evictConversationMessages(Long conversationId) {
        evict(conversationMessagesKey(conversationId));
    }
}
