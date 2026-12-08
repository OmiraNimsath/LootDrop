package com.omiranimsath.lootdrop.price;

import com.omiranimsath.lootdrop.game.Game;
import com.omiranimsath.lootdrop.game.GameRepository;
import com.omiranimsath.lootdrop.game.UnknownGameException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Reads price history for the game page's chart. */
@Service
public class PriceHistoryService {

    private final GameRepository games;
    private final PriceTrackerRepository trackers;
    private final PriceSnapshotRepository snapshots;

    public PriceHistoryService(GameRepository games, PriceTrackerRepository trackers,
            PriceSnapshotRepository snapshots) {
        this.games = games;
        this.trackers = trackers;
        this.snapshots = snapshots;
    }

    /** @throws UnknownGameException if LootDrop has no game with this ID */
    @Transactional(readOnly = true)
    public PriceHistory history(long gameId, String countryCode, PriceRange range) {
        Game game = games.findById(gameId).orElseThrow(() -> new UnknownGameException(gameId));
        Instant from = range.startBefore(Instant.now());

        List<PriceSnapshot> points = new ArrayList<>();
        if (from == null) {
            points.addAll(snapshots.findByGameAndCountryCodeOrderByRecordedAtAsc(game, countryCode));
        } else {
            // The price in effect when the range starts, so a price unchanged for months still draws a line.
            snapshots.findFirstByGameAndCountryCodeAndRecordedAtBeforeOrderByRecordedAtDesc(game, countryCode, from)
                    .ifPresent(points::add);
            points.addAll(snapshots.findByGameAndCountryCodeAndRecordedAtGreaterThanEqualOrderByRecordedAtAsc(
                    game, countryCode, from));
        }

        @Nullable Instant lastCheckedAt = trackers.findByGameAndCountryCode(game, countryCode)
                .map(PriceTracker::getLastCheckedAt)
                .orElse(null);
        return new PriceHistory(game, countryCode, points, lowest(game, countryCode), lastCheckedAt);
    }

    /**
     * The lowest price ever recorded, in the currency of the latest known price. Prices in a
     * currency the store no longer uses for this country can't be compared, so they are skipped.
     */
    private @Nullable PriceSnapshot lowest(Game game, String countryCode) {
        return snapshots.findFirstByGameAndCountryCodeAndPriceCurrencyNotNullOrderByRecordedAtDesc(game, countryCode)
                .map(latest -> snapshots
                        .findFirstByGameAndCountryCodeAndPriceCurrencyOrderByPriceFinalMinorAscRecordedAtAsc(
                                game, countryCode, latest.getPrice().currency())
                        .orElseThrow())
                .orElse(null);
    }
}
