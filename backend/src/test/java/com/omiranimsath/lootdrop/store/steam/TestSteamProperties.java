package com.omiranimsath.lootdrop.store.steam;

import com.omiranimsath.lootdrop.store.steam.SteamProperties.CircuitBreakerSettings;
import com.omiranimsath.lootdrop.store.steam.SteamProperties.RateLimitSettings;
import com.omiranimsath.lootdrop.store.steam.SteamProperties.RetrySettings;
import java.time.Duration;

/**
 * Builds {@link SteamProperties} for tests. The defaults keep tests fast: no retries and a
 * rate limit too generous to notice. Tests switch on what they need.
 */
final class TestSteamProperties {

    static final String USER_AGENT = "LootDrop-test/1.0";

    private final String baseUrl;
    private int batchSize = 50;
    private Duration readTimeout = Duration.ofMillis(500);
    private Duration ratePeriod = Duration.ofMillis(1);
    private Duration rateMaxWait = Duration.ofSeconds(5);
    private int maxAttempts = 1;
    private Duration initialBackoff = Duration.ofMillis(10);
    private Duration openDuration = Duration.ofSeconds(60);

    private TestSteamProperties(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    static TestSteamProperties forUrl(String baseUrl) {
        return new TestSteamProperties(baseUrl);
    }

    TestSteamProperties batchSize(int batchSize) {
        this.batchSize = batchSize;
        return this;
    }

    TestSteamProperties rateLimit(Duration period, Duration maxWait) {
        this.ratePeriod = period;
        this.rateMaxWait = maxWait;
        return this;
    }

    TestSteamProperties retries(int maxAttempts) {
        this.maxAttempts = maxAttempts;
        return this;
    }

    SteamProperties build() {
        return new SteamProperties(baseUrl, batchSize, Duration.ofSeconds(1), readTimeout, USER_AGENT,
                new RateLimitSettings(ratePeriod, rateMaxWait),
                new RetrySettings(maxAttempts, initialBackoff),
                new CircuitBreakerSettings(50, openDuration));
    }
}
