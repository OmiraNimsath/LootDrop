package com.omiranimsath.lootdrop.watch;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Watchlist settings, bound from {@code lootdrop.watches}.
 *
 * @param maxPerUser the most watches one account may have. Every watched game is checked on a
 *                   schedule, so this keeps one account from making LootDrop flood the store.
 */
@ConfigurationProperties("lootdrop.watches")
public record WatchProperties(int maxPerUser) {

    public WatchProperties {
        if (maxPerUser < 1) {
            throw new IllegalArgumentException("lootdrop.watches.max-per-user must be at least 1");
        }
    }
}
