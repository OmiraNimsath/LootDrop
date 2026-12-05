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
        String userAgent) {

    public SteamProperties {
        Objects.requireNonNull(baseUrl, "lootdrop.steam.base-url");
        Objects.requireNonNull(connectTimeout, "lootdrop.steam.connect-timeout");
        Objects.requireNonNull(readTimeout, "lootdrop.steam.read-timeout");
        Objects.requireNonNull(userAgent, "lootdrop.steam.user-agent");
        if (priceBatchSize < 1 || priceBatchSize > 100) {
            throw new IllegalArgumentException("lootdrop.steam.price-batch-size must be between 1 and 100");
        }
    }
}
