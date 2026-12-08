package com.omiranimsath.lootdrop.price;

import com.omiranimsath.lootdrop.game.Game;
import com.omiranimsath.lootdrop.store.Price;
import java.time.Instant;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Keeps price trackers and price history up to date. */
@Service
public class PriceTrackingService {

    private final PriceTrackerRepository trackers;
    private final PriceSnapshotRepository snapshots;
    private final PriceProperties properties;

    public PriceTrackingService(PriceTrackerRepository trackers, PriceSnapshotRepository snapshots,
            PriceProperties properties) {
        this.trackers = trackers;
        this.snapshots = snapshots;
        this.properties = properties;
    }

    /**
     * Makes sure the game is checked in this country, and records the price just read from the
     * store. Creates the tracker if this is the first watch, and wakes it up if it was idle.
     *
     * <p>Two users can start watching the same new game at the same moment. The tracker is
     * created with {@code INSERT ... ON CONFLICT DO NOTHING}, so the second insert waits for the
     * first and then does nothing, instead of failing on the unique constraint. The tracker row
     * is then locked until the transaction ends, so two price recordings can't interleave.
     *
     * @param price the current price, or null if the store shows none
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public PriceTracker startTracking(Game game, String countryCode, @Nullable Price price, Instant checkedAt) {
        trackers.insertIfAbsent(Objects.requireNonNull(game.getId()), countryCode, checkedAt);
        PriceTracker tracker = trackers.findWithLockByGameAndCountryCode(game, countryCode).orElseThrow();
        tracker.activate();
        recordCheck(tracker, price, checkedAt);
        return tracker;
    }

    /**
     * Records the result of a successful check. A new history point is written only when the
     * price, discount or availability changed, or on the very first check.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordCheck(PriceTracker tracker, @Nullable Price price, Instant checkedAt) {
        boolean firstCheck = tracker.getLastCheckedAt() == null;
        if (firstCheck || !Objects.equals(tracker.getLastPrice(), price)) {
            snapshots.save(new PriceSnapshot(tracker.getGame(), tracker.getCountryCode(), price, checkedAt));
        }
        tracker.recordCheck(price, checkedAt, checkedAt.plus(properties.checkInterval()));
    }
}
