package com.omiranimsath.lootdrop.price;

import com.omiranimsath.lootdrop.game.Game;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * A game's price history in one country, ready to draw as a step chart: each point's price holds
 * until the next point.
 *
 * @param points        oldest first. The first point may be older than the range start: it is the
 *                      price that was in effect when the range starts, so the chart doesn't begin empty.
 * @param lowest        the lowest price ever recorded, in the currency the game is sold in now;
 *                      null if it never had a price
 * @param lastCheckedAt when the store was last asked; the last point holds at least until then.
 *                      Null if the game isn't tracked in this country.
 */
public record PriceHistory(
        Game game,
        String countryCode,
        List<PriceSnapshot> points,
        @Nullable PriceSnapshot lowest,
        @Nullable Instant lastCheckedAt) {
}
