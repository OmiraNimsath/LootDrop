package com.omiranimsath.lootdrop.store;

import org.jspecify.annotations.Nullable;

/**
 * What a store tells us about one game.
 *
 * @param type            the store's own kind of item, for example "game" or "dlc"
 * @param free            true for free-to-play games, which have no price
 * @param comingSoon      true if the game is not released yet
 * @param releaseDateText the release date as the store displays it, for example "6 Dec, 2026"
 * @param price           null when the game has no price: free, or not on sale yet
 */
public record GameDetails(
        Store store,
        String storeGameId,
        String name,
        String type,
        @Nullable String headerImageUrl,
        String storeUrl,
        boolean free,
        boolean comingSoon,
        @Nullable String releaseDateText,
        @Nullable Price price) {
}
