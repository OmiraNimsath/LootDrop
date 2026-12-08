package com.omiranimsath.lootdrop.watch;

import org.jspecify.annotations.Nullable;

/**
 * When a watch sends an alert. At least one rule must be set.
 *
 * @param anyDiscount        alert when the game goes on sale at all
 * @param minDiscountPercent alert when the discount reaches this percentage (1-100); not with anyDiscount
 * @param targetPriceMinor   alert when the price drops to this or lower, in minor units (cents) of
 *                           the region's currency
 * @param onRelease          alert when a "coming soon" game is released
 * @param freeToKeep         alert when a paid game becomes free to keep (100% off)
 */
public record WatchRules(
        boolean anyDiscount,
        @Nullable Integer minDiscountPercent,
        @Nullable Long targetPriceMinor,
        boolean onRelease,
        boolean freeToKeep) {

    public WatchRules {
        if (minDiscountPercent != null && (minDiscountPercent < 1 || minDiscountPercent > 100)) {
            throw new IllegalArgumentException("minDiscountPercent must be 1-100");
        }
        if (targetPriceMinor != null && targetPriceMinor < 0) {
            throw new IllegalArgumentException("targetPriceMinor must not be negative");
        }
        if (anyDiscount && minDiscountPercent != null) {
            throw new IllegalArgumentException("Choose either anyDiscount or minDiscountPercent");
        }
        if (!anyDiscount && minDiscountPercent == null && targetPriceMinor == null && !onRelease && !freeToKeep) {
            throw new IllegalArgumentException("A watch needs at least one rule");
        }
    }
}
