package com.omiranimsath.lootdrop.epic;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * One game being given away, or about to be, as read from Epic's feed.
 *
 * @param epicKey            Epic's namespace and offer ID, "namespace:offerId": unique per offer
 * @param offerType          for example BASE_GAME, BUNDLE, ADD_ON, or OTHERS for a "mystery game" teaser
 * @param storeUrl           the game's store page, or Epic's free games page if the feed has none
 * @param normalPriceMinor   the price outside the promotion, in minor units; null if unknown
 * @param startsAt           when it becomes free
 * @param endsAt             when it stops being free
 */
public record EpicPromotion(
        String epicKey,
        String title,
        String offerType,
        @Nullable String imageUrl,
        String storeUrl,
        @Nullable Long normalPriceMinor,
        @Nullable String currency,
        Instant startsAt,
        Instant endsAt) {
}
