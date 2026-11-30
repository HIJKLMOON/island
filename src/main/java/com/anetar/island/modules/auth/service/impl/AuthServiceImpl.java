package com.anetar.island.modules.auth.service.impl;

import com.anetar.island.common.security.JwtTokenService;
import com.anetar.island.modules.auth.domain.SysUser;
import com.anetar.island.modules.auth.dto.request.LoginRequest;
import com.anetar.island.modules.auth.dto.request.RegisterRequest;
import com.anetar.island.modules.auth.dto.response.CurrentUserResponse;
import com.anetar.island.modules.auth.dto.response.LoginResponse;
import com.anetar.island.modules.auth.mapper.SysUserMapper;
import com.anetar.island.modules.auth.service.AuthService;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;

@Service
public class AuthServiceImpl implements AuthService {

    private static final String TOKEN_TYPE = "Bearer";
    private static final int STATUS_ENABLED = 1;

    private final SysUserMapper sysUserMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;

    public AuthServiceImpl(
        SysUserMapper sysUserMapper,
        PasswordEncoder passwordEncoder,
        JwtTokenService jwtTokenService
    ) {
        this.sysUserMapper = sysUserMapper;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
    }

    @Override
    public LoginResponse login(LoginRequest request) {
        SysUser user = sysUserMapper.findByUsername(request.username().trim());
        // 用户不存在与密码错误返回同样的提示，避免用户名枚举
        if (
            user == null ||
            !passwordEncoder.matches(request.password(), user.getPassword())
        ) {
            throw new BadCredentialsException("用户名或密码错误");
        }
        if (!Integer.valueOf(STATUS_ENABLED).equals(user.getStatus())) {
            throw new DisabledException("账号已被禁用");
        }
        return issueToken(user);
    }

    @Override
    public LoginResponse register(RegisterRequest request) {
        String username = request.username().trim();
        if (sysUserMapper.findByUsername(username) != null) {
            throw new IllegalArgumentException("用户名已存在");
        }

        SysUser user = new SysUser();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(request.password()));
        user.setNickname(normalizeNickname(request.nickname()));
        user.setStatus(STATUS_ENABLED);
        sysUserMapper.insert(user);
        return issueToken(user);
    }

    @Override
    public CurrentUserResponse currentUser(Jwt jwt) {
        Object userId = jwt.getClaim(JwtTokenService.CLAIM_USER_ID);
        Long id = userId instanceof Number number ? number.longValue() : null;
        return new CurrentUserResponse(
            id,
            jwt.getSubject(),
            jwt.getClaimAsString(JwtTokenService.CLAIM_NICKNAME)
        );
    }

    private LoginResponse issueToken(SysUser user) {
        JwtTokenService.IssuedToken token = jwtTokenService.issue(
            user.getId(),
            user.getUsername(),
            user.getNickname()
        );
        CurrentUserResponse profile = new CurrentUserResponse(
            user.getId(),
            user.getUsername(),
            user.getNickname()
        );
        return new LoginResponse(
            token.token(),
            TOKEN_TYPE,
            token.expiresInSeconds(),
            profile
        );
    }

    private static String normalizeNickname(String nickname) {
        if (nickname == null) {
            return null;
        }
        String trimmed = nickname.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
