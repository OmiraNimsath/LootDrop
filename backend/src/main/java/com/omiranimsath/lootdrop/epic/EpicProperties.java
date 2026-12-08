package com.omiranimsath.lootdrop.epic;

import java.time.Duration;
import java.util.Objects;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Settings for Epic's free games feed, bound from {@code lootdrop.epic.*}.
 *
 * @param baseUrl   the only host the client calls; tests point it at WireMock
 * @param country   the store region asked for. Epic's weekly free games are the same almost
 *                  everywhere, so one region serves every user.
 * @param syncDelay how long between two reads of the feed (3 hours)
 */
@ConfigurationProperties("lootdrop.epic")
public record EpicProperties(
        String baseUrl,
        String country,
        String locale,
        Duration connectTimeout,
        Duration readTimeout,
        String userAgent,
        Duration syncDelay) {

    public EpicProperties {
        Objects.requireNonNull(baseUrl, "lootdrop.epic.base-url");
        Objects.requireNonNull(country, "lootdrop.epic.country");
        Objects.requireNonNull(locale, "lootdrop.epic.locale");
        Objects.requireNonNull(connectTimeout, "lootdrop.epic.connect-timeout");
        Objects.requireNonNull(readTimeout, "lootdrop.epic.read-timeout");
        Objects.requireNonNull(userAgent, "lootdrop.epic.user-agent");
        Objects.requireNonNull(syncDelay, "lootdrop.epic.sync-delay");
    }
}
