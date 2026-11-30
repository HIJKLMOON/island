package com.anetar.island.common.security;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * JWT 配置，对应 application.yml 中的 island.security.jwt。
 */
@ConfigurationProperties(prefix = "island.security.jwt")
public record JwtProperties(String secret, String issuer, Duration ttl) {
    /** HS256 要求密钥长度不低于 256 位。 */
    private static final int MIN_SECRET_BYTES = 32;

    private static final String DEFAULT_ISSUER = "island";
    private static final Duration DEFAULT_TTL = Duration.ofHours(1);

    public JwtProperties {
        if (
            secret == null ||
            secret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES
        ) {
            throw new IllegalArgumentException(
                "island.security.jwt.secret 至少需要 " +
                    MIN_SECRET_BYTES +
                    " 字节，" +
                    "请通过环境变量 ISLAND_JWT_SECRET 提供足够长的密钥"
            );
        }
        issuer = issuer == null || issuer.isBlank() ? DEFAULT_ISSUER : issuer;
        ttl =
            ttl == null || ttl.isZero() || ttl.isNegative() ? DEFAULT_TTL : ttl;
    }
}
