package com.center.island.common.security;

import java.time.Instant;
import java.util.UUID;

import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

/**
 * 签发访问令牌。
 *
 * <p>载荷：{@code sub} 为用户名，{@code uid} 为用户 id，{@code nickname} 为昵称（非空时才写入）。
 */
@Component
public class JwtTokenService {

    public static final String CLAIM_USER_ID = "uid";
    public static final String CLAIM_NICKNAME = "nickname";

    private final JwtEncoder jwtEncoder;
    private final JwtProperties properties;

    public JwtTokenService(JwtEncoder jwtEncoder, JwtProperties properties) {
        this.jwtEncoder = jwtEncoder;
        this.properties = properties;
    }

    public IssuedToken issue(Long userId, String username, String nickname) {
        Instant issuedAt = Instant.now();
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer(properties.issuer())
                .subject(username)
                .issuedAt(issuedAt)
                .expiresAt(issuedAt.plus(properties.ttl()))
                .id(UUID.randomUUID().toString())
                .claim(CLAIM_USER_ID, userId);
        if (nickname != null && !nickname.isBlank()) {
            claims.claim(CLAIM_NICKNAME, nickname);
        }
        String token = jwtEncoder.encode(JwtEncoderParameters.from(claims.build())).getTokenValue();
        return new IssuedToken(token, properties.ttl().toSeconds());
    }

    /**
     * @param token            签名后的令牌
     * @param expiresInSeconds 有效期（秒）
     */
    public record IssuedToken(String token, long expiresInSeconds) {
    }
}
