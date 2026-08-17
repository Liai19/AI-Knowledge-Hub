package com.fitai.security;

import com.fitai.exception.UnauthorizedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

/**
 * 当前登录用户工具类。
 * 后续知识库 / 文档等资源归属校验统一通过 requireCurrentUserId() 获取当前用户 ID。
 */
public final class SecurityUtils {

    private SecurityUtils() {
    }

    public static Optional<CustomUserDetails> currentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof CustomUserDetails userDetails) {
            return Optional.of(userDetails);
        }
        return Optional.empty();
    }

    public static Long currentUserId() {
        return currentUser().map(CustomUserDetails::getId).orElse(null);
    }

    public static Long requireCurrentUserId() {
        return currentUser().map(CustomUserDetails::getId)
                .orElseThrow(() -> new UnauthorizedException("未登录或登录已过期"));
    }
}
