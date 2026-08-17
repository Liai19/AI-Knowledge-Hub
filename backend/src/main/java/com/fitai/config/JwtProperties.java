package com.fitai.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "jwt")
public class JwtProperties {

    /** JWT 签名密钥，来自环境变量 JWT_SECRET（禁止硬编码） */
    private String secret;

    /** Token 有效期（小时） */
    private long expireHours = 24;
}
