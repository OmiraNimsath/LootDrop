package com.omiranimsath.lootdrop.watch.web;

import com.omiranimsath.lootdrop.game.Game;
import com.omiranimsath.lootdrop.game.web.GamePreviewResponse.PriceResponse;
import com.omiranimsath.lootdrop.price.PriceTracker;
import com.omiranimsath.lootdrop.watch.Watch;
import com.omiranimsath.lootdrop.watch.WatchRules;
import java.time.Instant;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * A watch as the watchlist card and the game page show it.
 *
 * @param price         the price at the last check; null if the store showed none
 * @param lastCheckedAt when the price was last read from the store
 */
public record WatchResponse(
        long id,
        GameSummary game,
        String countryCode,
        @Nullable PriceResponse price,
        @Nullable Instant lastCheckedAt,
        RulesResponse rules,
        boolean paused,
        Instant createdAt) {

    static WatchResponse from(Watch watch) {
        PriceTracker tracker = watch.getTracker();
        return new WatchResponse(
                Objects.requireNonNull(watch.getId()),
                GameSummary.from(tracker.getGame()),
                tracker.getCountryCode(),
                PriceResponse.from(tracker.getLastPrice()),
                tracker.getLastCheckedAt(),
                RulesResponse.from(watch.getRules(), watch.getTargetCurrency()),
                watch.isPaused(),
                watch.getCreatedAt());
    }

    /** @param id LootDrop's own ID for the game, used for its price history */
    public record GameSummary(
            long id,
            String store,
            String storeGameId,
            String name,
            @Nullable String headerImageUrl,
            String storeUrl,
            boolean free,
            boolean comingSoon,
            @Nullable String releaseDateText) {

        static GameSummary from(Game game) {
            return new GameSummary(Objects.requireNonNull(game.getId()), game.getStore().name(), game.getStoreGameId(),
                    game.getName(), game.getHeaderImageUrl(), game.getStoreUrl(), game.isFree(), game.isComingSoon(),
                    game.getReleaseDateText());
        }
    }

    /** @param targetCurrency the currency of targetPriceMinor; null when there is no target */
    public record RulesResponse(
            boolean anyDiscount,
            @Nullable Integer minDiscountPercent,
            @Nullable Long targetPriceMinor,
            @Nullable String targetCurrency,
            boolean onRelease,
            boolean freeToKeep) {

        static RulesResponse from(WatchRules rules, @Nullable String targetCurrency) {
            return new RulesResponse(rules.anyDiscount(), rules.minDiscountPercent(), rules.targetPriceMinor(),
                    targetCurrency, rules.onRelease(), rules.freeToKeep());
        }
    }
}
