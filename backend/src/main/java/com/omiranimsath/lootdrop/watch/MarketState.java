package com.omiranimsath.lootdrop.watch;

import com.omiranimsath.lootdrop.game.Game;
import com.omiranimsath.lootdrop.price.PriceTracker;
import com.omiranimsath.lootdrop.store.Price;
import org.jspecify.annotations.Nullable;

/**
 * The facts alert rules look at: a game's current price in one region, and whether it is free to
 * play or not released yet.
 *
 * @param price null if the store shows no price
 */
public record MarketState(@Nullable Price price, boolean freeToPlay, boolean comingSoon) {

    public static MarketState of(PriceTracker tracker) {
        Game game = tracker.getGame();
        return new MarketState(tracker.getLastPrice(), game.isFree(), game.isComingSoon());
    }
}
