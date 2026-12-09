package dev.galib.enrollhub.security;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param secret base64-encoded HMAC key, at least 32 bytes
 * @param ttl    how long an access token is valid
 * @param issuer value of the "iss" claim
 */
@ConfigurationProperties(prefix = "app.jwt")
public record JwtProperties(String secret, Duration ttl, String issuer) {
}
