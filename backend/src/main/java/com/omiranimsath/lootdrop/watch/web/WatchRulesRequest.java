package com.omiranimsath.lootdrop.watch.web;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.omiranimsath.lootdrop.watch.WatchRules;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.PositiveOrZero;
import org.jspecify.annotations.Nullable;

/**
 * The rules part of a watch request. A missing yes/no rule means "no".
 *
 * @param minDiscountPercent alert at this discount or more, 1-100; not together with anyDiscount
 * @param targetPriceMinor   alert at this price or lower, in minor units (cents) of the region's currency
 */
public record WatchRulesRequest(
        @Nullable Boolean anyDiscount,
        @Nullable @Min(1) @Max(100) Integer minDiscountPercent,
        // 1 billion minor units: far above any game's price, and safely inside every integer type.
        @Nullable @PositiveOrZero @Max(1_000_000_000) Long targetPriceMinor,
        @Nullable Boolean onRelease,
        @Nullable Boolean freeToKeep) {

    @JsonIgnore
    @AssertTrue(message = "Choose either anyDiscount or minDiscountPercent, not both")
    public boolean isDiscountRuleClear() {
        return !(Boolean.TRUE.equals(anyDiscount) && minDiscountPercent != null);
    }

    @JsonIgnore
    @AssertTrue(message = "Choose at least one rule")
    public boolean isAnyRuleChosen() {
        return Boolean.TRUE.equals(anyDiscount) || minDiscountPercent != null || targetPriceMinor != null
                || Boolean.TRUE.equals(onRelease) || Boolean.TRUE.equals(freeToKeep);
    }

    /** Call only after validation. */
    WatchRules toRules() {
        return new WatchRules(Boolean.TRUE.equals(anyDiscount), minDiscountPercent, targetPriceMinor,
                Boolean.TRUE.equals(onRelease), Boolean.TRUE.equals(freeToKeep));
    }
}
