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

    /** Epic's "mystery game" teasers: shown as coming next, but never announced as free. */
    public boolean isTeaser() {
        return "OTHERS".equals(offerType);
    }
}
