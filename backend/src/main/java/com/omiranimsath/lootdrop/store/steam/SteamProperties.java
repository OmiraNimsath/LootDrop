package com.omiranimsath.lootdrop.store.steam;

import java.time.Duration;
import java.util.Objects;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Settings for the Steam client, bound from {@code lootdrop.steam.*} in application.yml.
 *
 * @param baseUrl        the only host the client ever calls; tests point it at WireMock
 * @param priceBatchSize app IDs per batched price request (100 worked when tested on 2026-12-05)
 * @param userAgent      sent with every request, so Steam can see who is calling
 */
@ConfigurationProperties("lootdrop.steam")
public record SteamProperties(
        String baseUrl,
        int priceBatchSize,
        Duration connectTimeout,
        Duration readTimeout,
        String userAgent,
        RateLimitSettings rateLimit,
        RetrySettings retry,
        CircuitBreakerSettings circuitBreaker) {

    public SteamProperties {
        Objects.requireNonNull(baseUrl, "lootdrop.steam.base-url");
        Objects.requireNonNull(connectTimeout, "lootdrop.steam.connect-timeout");
        Objects.requireNonNull(readTimeout, "lootdrop.steam.read-timeout");
        Objects.requireNonNull(userAgent, "lootdrop.steam.user-agent");
        Objects.requireNonNull(rateLimit, "lootdrop.steam.rate-limit");
        Objects.requireNonNull(retry, "lootdrop.steam.retry");
        Objects.requireNonNull(circuitBreaker, "lootdrop.steam.circuit-breaker");
        if (priceBatchSize < 1 || priceBatchSize > 100) {
            throw new IllegalArgumentException("lootdrop.steam.price-batch-size must be between 1 and 100");
        }
    }

    /**
     * At most one request per {@code period}, shared by every caller in this process.
     *
     * @param maxWait how long a caller may queue for its turn before giving up
     */
    public record RateLimitSettings(Duration period, Duration maxWait) {
    }

    /**
     * @param maxAttempts    total tries, including the first (1 means no retries)
     * @param initialBackoff wait before the first retry; it doubles each time, with random jitter
     */
    public record RetrySettings(int maxAttempts, Duration initialBackoff) {
    }

    /**
     * @param failureRateThreshold percentage of failed recent calls that opens the circuit
     * @param openDuration         how long to stop calling Steam once the circuit is open
     */
    public record CircuitBreakerSettings(int failureRateThreshold, Duration openDuration) {
    }
}
