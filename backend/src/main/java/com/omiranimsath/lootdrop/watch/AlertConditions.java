package com.omiranimsath.lootdrop.watch;

import com.omiranimsath.lootdrop.store.Price;
import org.jspecify.annotations.Nullable;

/** Whether each rule's condition holds in a market state. A rule that is turned off never holds. */
final class AlertConditions {

    private AlertConditions() {
    }

    static boolean discount(WatchRules rules, MarketState state) {
        Integer minimum = rules.anyDiscount() ? Integer.valueOf(1) : rules.minDiscountPercent();
        return minimum != null && state.price() != null && state.price().discountPercent() >= minimum;
    }

    /** Only compares prices in the target's currency: a price in another currency never meets it. */
    static boolean target(WatchRules rules, @Nullable String targetCurrency, MarketState state) {
        Price price = state.price();
        return rules.targetPriceMinor() != null && price != null && price.currency().equals(targetCurrency)
                && price.finalMinor() <= rules.targetPriceMinor();
    }

    static boolean released(WatchRules rules, MarketState state) {
        return rules.onRelease() && !state.comingSoon();
    }

    /** A normally paid game at 0 (100% off). Free-to-play games are always 0, so they don't count. */
    static boolean freeToKeep(WatchRules rules, MarketState state) {
        Price price = state.price();
        return rules.freeToKeep() && !state.freeToPlay() && price != null
                && price.finalMinor() == 0 && price.initialMinor() > 0;
    }
}
