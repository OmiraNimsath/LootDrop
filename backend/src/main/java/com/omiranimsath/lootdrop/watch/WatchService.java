package com.omiranimsath.lootdrop.watch;

import com.omiranimsath.lootdrop.game.Game;
import com.omiranimsath.lootdrop.game.GameCatalog;
import com.omiranimsath.lootdrop.price.PriceTracker;
import com.omiranimsath.lootdrop.price.PriceTrackerRepository;
import com.omiranimsath.lootdrop.price.PriceTrackingService;
import com.omiranimsath.lootdrop.store.GameDetails;
import com.omiranimsath.lootdrop.store.Price;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.hibernate.exception.ConstraintViolationException;
import org.jspecify.annotations.Nullable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** A user's watchlist. Every method works only on the given user's own watches. */
@Service
public class WatchService {

    private final WatchRepository watches;
    private final GameCatalog games;
    private final PriceTrackingService tracking;
    private final PriceTrackerRepository trackers;
    private final WatchProperties properties;

    public WatchService(WatchRepository watches, GameCatalog games, PriceTrackingService tracking,
            PriceTrackerRepository trackers, WatchProperties properties) {
        this.watches = watches;
        this.games = games;
        this.tracking = tracking;
        this.trackers = trackers;
        this.properties = properties;
    }

    /**
     * Starts watching a game. The caller fetches {@code details} from the store first, outside
     * this transaction, so no database connection is held while waiting for the store.
     *
     * <p>Saves the game, makes sure its price is tracked in the user's region, and records the
     * current price as the first point of its history if nobody tracked it before.
     *
     * @throws WatchLimitReachedException if the user has the most watches allowed
     * @throws AlreadyWatchingException   if the user already watches this game in this region
     * @throws NoPriceForTargetException  if a target price is asked for but the game has no price
     */
    @Transactional
    public Watch create(long userId, GameDetails details, String countryCode, WatchRules rules) {
        // Two requests at once could both pass this check; going one over the cap is harmless.
        if (watches.countByUserId(userId) >= properties.maxPerUser()) {
            throw new WatchLimitReachedException(properties.maxPerUser());
        }
        Instant now = now();
        Game game = games.save(details, now);
        PriceTracker tracker = tracking.startTracking(game, countryCode, details.price(), now);
        if (watches.existsByUserIdAndTracker(userId, tracker)) {
            throw new AlreadyWatchingException();
        }
        try {
            return watches.saveAndFlush(new Watch(userId, tracker, rules, targetCurrency(rules, tracker), now));
        } catch (DataIntegrityViolationException e) {
            // The same game added twice at once (a double click) passes the check above twice.
            if (violates(e, "watch_user_tracker_key")) {
                throw new AlreadyWatchingException();
            }
            throw e;
        }
    }

    /** @throws WatchNotFoundException if there is no such watch, or it is another user's */
    @Transactional(readOnly = true)
    public Watch find(long userId, long watchId) {
        return watches.findByIdAndUserId(watchId, userId).orElseThrow(WatchNotFoundException::new);
    }

    @Transactional(readOnly = true)
    public Page<Watch> list(long userId, WatchSort sort, int page, int size) {
        return list(userId, null, sort, page, size);
    }

    /** @param gameId only this game's watches; null for all */
    @Transactional(readOnly = true)
    public Page<Watch> list(long userId, @Nullable Long gameId, WatchSort sort, int page, int size) {
        PageRequest request = PageRequest.of(page, size);
        if (gameId != null) {
            return watches.findByGame(userId, gameId, request);
        }
        return switch (sort) {
            case NEWEST -> watches.findNewestFirst(userId, request);
            case BIGGEST_DISCOUNT -> watches.findBiggestDiscountFirst(userId, request);
        };
    }

    /**
     * Replaces the rules, pauses or resumes. A null argument leaves that part as it is.
     *
     * @throws WatchNotFoundException    if there is no such watch, or it is another user's
     * @throws NoPriceForTargetException if a target price is asked for but the game has no price
     */
    @Transactional
    public Watch update(long userId, long watchId, @Nullable WatchRules rules, @Nullable Boolean paused) {
        Watch watch = lockForChange(userId, watchId);
        if (rules != null) {
            watch.changeRules(rules, targetCurrency(rules, watch.getTracker()), MarketState.of(watch.getTracker()));
        }
        if (paused != null) {
            watch.setPaused(paused);
        }
        return watch;
    }

    /**
     * Stops watching. If nobody else watches the game in that region, its tracker goes idle so
     * the scheduler stops checking it. The price history is kept.
     *
     * @throws WatchNotFoundException if there is no such watch, or it is another user's
     */
    @Transactional
    public void delete(long userId, long watchId) {
        // With the tracker locked, someone starting to watch the same game right now waits for
        // this transaction, and then wakes the tracker up again, instead of the two racing.
        Watch watch = lockForChange(userId, watchId);
        PriceTracker tracker = watch.getTracker();
        watches.delete(watch);
        watches.flush();
        if (!watches.existsByTracker(tracker)) {
            tracker.markIdle();
        }
    }

    /**
     * Locks the watch's tracker, then reads the watch. The worker evaluates alert rules while
     * holding the same lock, so a user's change can't overwrite the rules' armed state that an
     * evaluation just saved, or the other way round. Reading the watch only after the lock
     * means it is the latest version.
     */
    private Watch lockForChange(long userId, long watchId) {
        long trackerId = watches.findTrackerIdByIdAndUserId(watchId, userId).orElseThrow(WatchNotFoundException::new);
        trackers.findWithLockById(trackerId).orElseThrow(WatchNotFoundException::new);
        return find(userId, watchId);
    }

    /** The target price is in the currency the game is sold in, in the watch's region. */
    private static @Nullable String targetCurrency(WatchRules rules, PriceTracker tracker) {
        if (rules.targetPriceMinor() == null) {
            return null;
        }
        Price price = tracker.getLastPrice();
        if (price == null) {
            throw new NoPriceForTargetException();
        }
        return price.currency();
    }

    /** PostgreSQL keeps microseconds; truncating means the time returned equals the one read back. */
    private static Instant now() {
        return Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    private static boolean violates(DataIntegrityViolationException e, String constraintName) {
        return e.getCause() instanceof ConstraintViolationException violation
                && constraintName.equals(violation.getConstraintName());
    }
}
