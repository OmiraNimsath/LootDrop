package com.omiranimsath.lootdrop.alert;

import com.omiranimsath.lootdrop.store.Price;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * What an alert says, captured when it fired and stored as JSON with the notification. Later
 * changes (a new price, a renamed game) don't change an alert already sent.
 *
 * @param gameId      LootDrop's game ID, for a link to the game page; null for Epic games
 * @param price       the price that triggered the alert; null if there was none
 * @param lowestPrice the lowest price LootDrop ever recorded for the game in this store region,
 *                    in the same currency as {@code price}; null if unknown (alerts saved before
 *                    it was added, Epic games)
 * @param endsAt      when a free-game offer ends, if known
 */
public record AlertPayload(
        @Nullable Long gameId,
        String gameName,
        @Nullable String storeUrl,
        @Nullable String imageUrl,
        @Nullable String countryCode,
        @Nullable Price price,
        @Nullable Price lowestPrice,
        @Nullable Long targetPriceMinor,
        @Nullable String targetCurrency,
        @Nullable Instant endsAt) {
}
