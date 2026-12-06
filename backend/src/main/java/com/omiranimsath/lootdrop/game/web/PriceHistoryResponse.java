package com.omiranimsath.lootdrop.game.web;

import com.omiranimsath.lootdrop.game.web.GamePreviewResponse.PriceResponse;
import com.omiranimsath.lootdrop.price.PriceHistory;
import com.omiranimsath.lootdrop.price.PriceRange;
import com.omiranimsath.lootdrop.price.PriceSnapshot;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * Body of {@code GET /api/games/{id}/prices}. See {@link PriceHistory} for what the fields mean.
 *
 * @param points a step chart: each point's price holds until the next one; a null price means
 *               the game wasn't for sale (free, not released, or not sold in this country)
 */
public record PriceHistoryResponse(
        long gameId,
        String countryCode,
        String range,
        List<Point> points,
        @Nullable Point lowest,
        @Nullable Instant lastCheckedAt) {

    static PriceHistoryResponse from(PriceHistory history, PriceRange range) {
        return new PriceHistoryResponse(
                Objects.requireNonNull(history.game().getId()),
                history.countryCode(),
                range.label(),
                history.points().stream().map(Point::from).toList(),
                history.lowest() == null ? null : Point.from(history.lowest()),
                history.lastCheckedAt());
    }

    public record Point(Instant recordedAt, @Nullable PriceResponse price) {

        static Point from(PriceSnapshot snapshot) {
            return new Point(snapshot.getRecordedAt(), PriceResponse.from(snapshot.getPrice()));
        }
    }
}
