package com.hassanelbadawy.stockroom.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;

/**
 * JWT settings bound from {@code app.jwt.*}.
 *
 * <p>Fails fast at startup when the secret is too short for HS256, instead of
 * throwing an obscure {@code WeakKeyException} on the first login.
 */
@ConfigurationProperties(prefix = "app.jwt")
public record JwtProperties(String secret, String issuer, Duration ttl) {

    public JwtProperties {
        if (!StringUtils.hasText(secret) || secret.getBytes(java.nio.charset.StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException(
                    "app.jwt.secret must be set and at least 32 bytes long (HS256 requires a 256-bit key)");
        }
        if (ttl == null || ttl.isNegative() || ttl.isZero()) {
            throw new IllegalStateException("app.jwt.ttl must be a positive duration, e.g. PT1H");
        }
        if (!StringUtils.hasText(issuer)) {
            throw new IllegalStateException("app.jwt.issuer must be set");
        }
    }
}
