package com.omiranimsath.lootdrop.epic;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** A row of the epic_free_game table. */
public record EpicFreeGame(
        long id,
        String epicKey,
        String title,
        String offerType,
        @Nullable String imageUrl,
        String storeUrl,
        @Nullable Long normalPriceMinor,
        @Nullable String currency,
        Instant startsAt,
        Instant endsAt,
        @Nullable Instant announcedAt) {

    /**
     * Epic's "mystery game" teasers: shown, but never announced as free. A teaser is an OTHERS
     * offer without a store page of its own. Epic reveals the game by renaming that same offer
     * and giving it a store page, still as OTHERS (Skull and Bones Deluxe Edition, 10 Dec 2026),
     * and from then on it is a free game like any other.
     */
    public boolean isTeaser() {
        return "OTHERS".equals(offerType) && EpicFeedParser.FREE_GAMES_PAGE.equals(storeUrl);
    }
}
