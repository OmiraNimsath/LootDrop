package com.omiranimsath.lootdrop.check;

import com.omiranimsath.lootdrop.game.GameRepository;
import com.omiranimsath.lootdrop.price.PriceProperties;
import com.omiranimsath.lootdrop.price.PriceTracker;
import com.omiranimsath.lootdrop.price.PriceTrackerRepository;
import com.omiranimsath.lootdrop.price.PriceTrackingService;
import com.omiranimsath.lootdrop.store.GameDetails;
import com.omiranimsath.lootdrop.store.Price;
import com.omiranimsath.lootdrop.store.PriceLookup;
import com.omiranimsath.lootdrop.store.Store;
import com.omiranimsath.lootdrop.watch.WatchRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The database side of a price check. Each method is its own short transaction; the store is
 * called between them, so no database connection is held while waiting for the store.
 */
@Service
public class PriceCheckRecorder {

    /** What the worker needs to check one tracker. */
    public record TrackerToCheck(long trackerId, long gameId, Store store, String storeGameId, boolean detailsStale) {
    }

    private final PriceTrackerRepository trackers;
    private final WatchRepository watches;
    private final GameRepository games;
    private final PriceTrackingService tracking;
    private final PriceProperties properties;

    public PriceCheckRecorder(PriceTrackerRepository trackers, WatchRepository watches, GameRepository games,
            PriceTrackingService tracking, PriceProperties properties) {
        this.trackers = trackers;
        this.watches = watches;
        this.games = games;
        this.tracking = tracking;
        this.properties = properties;
    }

    /**
     * The trackers still worth checking. A tracker nobody watches any more (for example because
     * its watchers deleted their accounts) is set IDLE here and skipped.
     */
    @Transactional
    public List<TrackerToCheck> prepare(Collection<Long> trackerIds, Instant now) {
        List<TrackerToCheck> toCheck = new ArrayList<>();
        for (PriceTracker tracker : trackers.findAllWithGameByIdIn(trackerIds)) {
            if (tracker.getStatus() != PriceTracker.Status.ACTIVE) {
                continue;
            }
            if (!watches.existsByTracker(tracker)) {
                tracker.markIdle();
                continue;
            }
            var game = tracker.getGame();
            boolean stale = game.getDetailsSyncedAt().isBefore(now.minus(properties.detailsMaxAge()));
            toCheck.add(new TrackerToCheck(Objects.requireNonNull(tracker.getId()), Objects.requireNonNull(game.getId()),
                    game.getStore(), game.getStoreGameId(), stale));
        }
        return toCheck;
    }

    /**
     * Records what the store answered. Safe to run twice for the same check (a redelivered
     * message): the same price again writes no new history point.
     */
    @Transactional
    public void recordResult(long trackerId, PriceLookup lookup, Instant checkedAt) {
        PriceTracker tracker = trackers.findWithLockById(trackerId).orElse(null);
        if (tracker == null || tracker.getStatus() != PriceTracker.Status.ACTIVE) {
            return;
        }
        @Nullable Price price = switch (lookup) {
            case PriceLookup.Priced priced -> priced.price();
            // No price: free, not released yet, or no longer sold here. All show as "not for sale".
            case PriceLookup.Unpriced unpriced -> null;
            case PriceLookup.NotFound notFound -> null;
        };
        tracking.recordCheck(tracker, price, checkedAt);
    }

    /** Records that the store didn't answer, and schedules a retry with a growing delay. */
    @Transactional
    public void recordFailure(long trackerId, Instant now) {
        trackers.findWithLockById(trackerId).ifPresent(tracker ->
                tracker.recordFailure(now.plus(properties.retryDelay(tracker.getConsecutiveFailures() + 1))));
    }

    @Transactional
    public void refreshDetails(long gameId, GameDetails details, Instant now) {
        games.findById(gameId).ifPresent(game -> game.updateDetails(details, now));
    }
}
