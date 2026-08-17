package com.fitai.service;

import com.fitai.cache.CacheService;
import com.fitai.config.CacheProperties;
import com.fitai.dto.LoginRequest;
import com.fitai.dto.RegisterRequest;
import com.fitai.entity.User;
import com.fitai.exception.BusinessException;
import com.fitai.mapper.UserMapper;
import com.fitai.security.CustomUserDetails;
import com.fitai.security.JwtService;
import com.fitai.security.SecurityUtils;
import com.fitai.vo.LoginResponse;
import com.fitai.vo.UserVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final CacheService cacheService;
    private final CacheProperties cacheProperties;

    @Transactional
    public LoginResponse register(RegisterRequest request) {
        if (userMapper.countByUsername(request.getUsername()) > 0) {
            throw new BusinessException(40901, "用户名已存在");
        }
        User user = new User();
        user.setUsername(request.getUsername());
        user.setPasswordHash(passwordEncoder.encode(request.getPassword()));
        user.setNickname(request.getNickname() != null && !request.getNickname().isBlank()
                ? request.getNickname() : request.getUsername());
        user.setEmail(request.getEmail());
        user.setRole("USER");
        user.setStatus(1);
        userMapper.insert(user);

        User saved = userMapper.findById(user.getId());
        log.info("用户注册成功: id={}, username={}", saved.getId(), saved.getUsername());
        return buildLoginResponse(saved);
    }

    public LoginResponse login(LoginRequest request) {
        User user = userMapper.findByUsername(request.getUsername());
        if (user == null || !passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            throw new BusinessException(40002, "用户名或密码错误");
        }
        if (user.getStatus() == null || user.getStatus() != 1) {
            throw new BusinessException(40301, "账号已被禁用，请联系管理员");
        }
        log.info("用户登录成功: id={}, username={}", user.getId(), user.getUsername());
        return buildLoginResponse(user);
    }

    public UserVO me() {
        Long userId = SecurityUtils.requireCurrentUserId();
        String cacheKey = cacheService.userProfileKey(userId);
        var cached = cacheService.get(cacheKey, UserVO.class);
        if (cached.isPresent()) {
            return cached.get();
        }
        User user = userMapper.findById(userId);
        if (user == null) {
            throw new BusinessException(40401, "用户不存在");
        }
        UserVO vo = toUserVO(user);
        cacheService.put(cacheKey, vo, cacheProperties.getUserProfileTtlSeconds());
        return vo;
    }

    public void logout() {
        CustomUserDetails user = SecurityUtils.currentUser().orElse(null);
        if (user != null) {
            cacheService.evictUserProfile(user.getId());
        }
        log.info("用户退出登录: username={}", user == null ? "?" : user.getUsername());
        // JWT 为无状态令牌，服务端登出 = 客户端丢弃 Token；
        // 后续 Phase 7 可引入 Redis 黑名单实现服务端强制失效
    }

    private LoginResponse buildLoginResponse(User user) {
        return LoginResponse.builder()
                .token(jwtService.generateToken(user))
                .tokenType("Bearer")
                .user(toUserVO(user))
                .build();
    }

    private UserVO toUserVO(User user) {
        return UserVO.builder()
                .id(user.getId())
                .username(user.getUsername())
                .nickname(user.getNickname())
                .email(user.getEmail())
                .role(user.getRole())
                .status(user.getStatus())
                .createdAt(user.getCreatedAt())
                .build();
    }
}
