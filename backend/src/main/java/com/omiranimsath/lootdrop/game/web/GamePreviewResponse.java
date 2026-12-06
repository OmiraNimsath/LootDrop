package com.omiranimsath.lootdrop.game.web;

import com.omiranimsath.lootdrop.store.GameDetails;
import com.omiranimsath.lootdrop.store.Price;
import org.jspecify.annotations.Nullable;

/**
 * What the preview card shows before a game is added to the watchlist.
 * API types are kept separate from the store model, so the store code can change
 * without changing the JSON the frontend relies on.
 *
 * @param price   null for free games and games without a price yet
 * @param country the region the price is for
 */
public record GamePreviewResponse(
        String store,
        String storeGameId,
        String name,
        String type,
        @Nullable String headerImageUrl,
        String storeUrl,
        boolean free,
        boolean comingSoon,
        @Nullable String releaseDateText,
        @Nullable PriceResponse price,
        String country) {

    static GamePreviewResponse from(GameDetails game, String country) {
        return new GamePreviewResponse(
                game.store().name(),
                game.storeGameId(),
                game.name(),
                game.type(),
                game.headerImageUrl(),
                game.storeUrl(),
                game.free(),
                game.comingSoon(),
                game.releaseDateText(),
                PriceResponse.from(game.price()),
                country);
    }

    /** Money in minor units (cents) plus the currency; the frontend formats it for display. */
    public record PriceResponse(String currency, long initialMinor, long finalMinor, int discountPercent) {

        public static @Nullable PriceResponse from(@Nullable Price price) {
            return price == null
                    ? null
                    : new PriceResponse(price.currency(), price.initialMinor(), price.finalMinor(), price.discountPercent());
        }
    }
}
