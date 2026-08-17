package com.fitai.security;

import com.fitai.config.JwtProperties;
import com.fitai.entity.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Date;

@Slf4j
@Service
@RequiredArgsConstructor
public class JwtService {

    private final JwtProperties jwtProperties;
    private SecretKey signingKey;

    public String generateToken(User user) {
        long expireMillis = jwtProperties.getExpireHours() * 3600_000L;
        Date now = new Date();
        return Jwts.builder()
                .subject(user.getUsername())
                .claim("uid", user.getId())
                .claim("role", user.getRole())
                .issuedAt(now)
                .expiration(new Date(now.getTime() + expireMillis))
                .signWith(signingKey())
                .compact();
    }

    public Claims parseToken(String token) {
        return Jwts.parser()
                .verifyWith(signingKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    private synchronized SecretKey signingKey() {
        if (signingKey == null) {
            signingKey = buildKey();
        }
        return signingKey;
    }

    private SecretKey buildKey() {
        byte[] keyBytes;
        String secret = jwtProperties.getSecret();
        if (secret == null || secret.isBlank()) {
            log.warn("JWT_SECRET 未配置，已生成随机密钥；重启后所有已签发 Token 将失效，请配置环境变量 JWT_SECRET");
            keyBytes = new byte[32];
            new SecureRandom().nextBytes(keyBytes);
        } else {
            // 对任意长度 Secret 做 SHA-256，得到固定 256bit 密钥，满足 HS256 强度要求
            try {
                keyBytes = MessageDigest.getInstance("SHA-256")
                        .digest(secret.getBytes(StandardCharsets.UTF_8));
            } catch (NoSuchAlgorithmException e) {
                throw new IllegalStateException("SHA-256 算法不可用", e);
            }
        }
        return new SecretKeySpec(keyBytes, "HmacSHA256");
    }
}
