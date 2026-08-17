package com.fitai.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "app.cache")
public class CacheProperties {

    /** 用户信息缓存 TTL（秒） */
    private long userProfileTtlSeconds = 1800;

    /** 会话消息缓存 TTL（秒） */
    private long conversationMessagesTtlSeconds = 600;
}
