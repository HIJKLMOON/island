package com.anetar.island.modules.auth.dto.response;

/**
 * @param accessToken 访问令牌
 * @param tokenType   令牌类型，固定为 Bearer
 * @param expiresIn   有效期（秒）
 * @param user        当前用户信息
 */
public record LoginResponse(
    String accessToken,
    String tokenType,
    long expiresIn,
    CurrentUserResponse user
) {}
