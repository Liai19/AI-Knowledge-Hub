package com.fitai.security;

import com.fitai.config.JwtProperties;
import com.fitai.entity.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JwtServiceTest {

    private static final String SECRET = "unit-test-secret-0123456789abcdef0123456789abcdef";

    private JwtService service(long expireHours) {
        JwtProperties properties = new JwtProperties();
        properties.setSecret(SECRET);
        properties.setExpireHours(expireHours);
        return new JwtService(properties);
    }

    private User user() {
        User user = new User();
        user.setId(1L);
        user.setUsername("tester");
        user.setRole("USER");
        return user;
    }

    @Test
    void generateAndParseToken() {
        JwtService service = service(1);
        String token = service.generateToken(user());

        Claims claims = service.parseToken(token);
        assertEquals("tester", claims.getSubject());
        assertEquals(1L, ((Number) claims.get("uid")).longValue());
        assertEquals("USER", claims.get("role", String.class));
    }

    @Test
    void tamperedTokenIsRejected() {
        JwtService service = service(1);
        String token = service.generateToken(user());
        String tampered = token.substring(0, token.length() - 3) + "abc";

        assertThrows(JwtException.class, () -> service.parseToken(tampered));
    }

    @Test
    void expiredTokenIsRejected() {
        JwtService service = service(-1);
        String token = service.generateToken(user());

        assertThrows(JwtException.class, () -> service.parseToken(token));
    }
}
