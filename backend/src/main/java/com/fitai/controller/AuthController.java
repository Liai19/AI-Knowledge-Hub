package com.fitai.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import com.fitai.common.ApiResponse;
import com.fitai.dto.LoginRequest;
import com.fitai.dto.RegisterRequest;
import com.fitai.service.AuthService;
import com.fitai.vo.LoginResponse;
import com.fitai.vo.UserVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@Tag(name = "认证", description = "注册 / 登录 / 当前用户 / 登出")
public class AuthController {

    private final AuthService authService;

    @PostMapping("/register")
    @Operation(summary = "用户注册", description = "校验用户名唯一性与参数合法性，BCrypt 加密密码，返回 JWT 与用户信息")
    public ApiResponse<LoginResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ApiResponse.ok(authService.register(request));
    }

    @PostMapping("/login")
    @Operation(summary = "用户登录", description = "校验用户名与密码，签发 JWT Token")
    public ApiResponse<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        return ApiResponse.ok(authService.login(request));
    }

    @GetMapping("/me")
    @Operation(summary = "获取当前用户", description = "需要 Bearer Token；用户信息经 Redis 缓存（TTL 30 分钟）")
    public ApiResponse<UserVO> me() {
        return ApiResponse.ok(authService.me());
    }

    @PostMapping("/logout")
    @Operation(summary = "退出登录", description = "需要 Bearer Token；客户端丢弃 Token 并失效用户缓存")
    public ApiResponse<Void> logout() {
        authService.logout();
        return ApiResponse.ok();
    }
}
