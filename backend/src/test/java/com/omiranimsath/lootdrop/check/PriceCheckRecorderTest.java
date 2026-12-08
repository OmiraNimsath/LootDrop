package com.omiranimsath.lootdrop.check;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.omiranimsath.lootdrop.alert.AlertService;
import com.omiranimsath.lootdrop.check.PriceCheckRecorder.TrackerToCheck;
import com.omiranimsath.lootdrop.game.Game;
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
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * The decisions the worker's database side makes, with the repositories replaced by mocks. The
 * same code also runs against PostgreSQL and the queues in {@link PriceCheckFlowIntegrationTest}.
 */
class PriceCheckRecorderTest {

    private static final Instant NOW = Instant.parse("2026-12-07T10:00:00Z");

    private final PriceTrackerRepository trackers = mock(PriceTrackerRepository.class);
    private final WatchRepository watches = mock(WatchRepository.class);
    private final GameRepository games = mock(GameRepository.class);
    private final PriceTrackingService tracking = mock(PriceTrackingService.class);
    private final AlertService alerts = mock(AlertService.class);
    // Check every 6 hours; first retry after 15 minutes; details older than a day are refreshed.
    private final PriceProperties properties = new PriceProperties(Duration.ofHours(6), Duration.ofMinutes(15), 1000,
            2, Duration.ofMinutes(15), Duration.ofDays(1));
    private final PriceCheckRecorder recorder = new PriceCheckRecorder(trackers, watches, games, tracking, alerts,
            properties);

    // ---------- prepare ----------

    @Test
    void aTrackerNobodyWatchesAnyMoreIsSetIdleInsteadOfChecked() {
        Game hades = game(1, "1145360", false, NOW);
        PriceTracker watched = tracker(10, hades, "LK");
        PriceTracker abandoned = tracker(11, hades, "US");
        PriceTracker alreadyIdle = tracker(12, hades, "GB");
        alreadyIdle.markIdle();
        when(trackers.findAllWithGameByIdIn(List.of(10L, 11L, 12L))).thenReturn(List.of(watched, abandoned, alreadyIdle));
        when(watches.existsByTracker(watched)).thenReturn(true);
        when(watches.existsByTracker(abandoned)).thenReturn(false);

        List<TrackerToCheck> toCheck = recorder.prepare(List.of(10L, 11L, 12L), NOW);

        assertThat(toCheck).containsExactly(new TrackerToCheck(10, 1, Store.STEAM, "1145360", false));
        assertThat(abandoned.getStatus()).isEqualTo(PriceTracker.Status.IDLE);
        verify(watches, never()).existsByTracker(alreadyIdle);
    }

    @Test
    void aGameWhoseDetailsAreOlderThanADayHasThemRefreshedWithTheCheck() {
        Game fresh = game(1, "1145360", false, NOW.minus(Duration.ofHours(23)));
        Game stale = game(2, "413150", false, NOW.minus(Duration.ofHours(25)));
        PriceTracker freshTracker = tracker(10, fresh, "LK");
        PriceTracker staleTracker = tracker(20, stale, "LK");
        when(trackers.findAllWithGameByIdIn(List.of(10L, 20L))).thenReturn(List.of(freshTracker, staleTracker));
        when(watches.existsByTracker(any())).thenReturn(true);

        List<TrackerToCheck> toCheck = recorder.prepare(List.of(10L, 20L), NOW);

        assertThat(toCheck).extracting(TrackerToCheck::trackerId, TrackerToCheck::detailsStale)
                .containsExactly(tuple(10L, false),
                        tuple(20L, true));
    }

    // ---------- recordResult ----------

    @Test
    void aPriceIsRecordedAndThenTheWatchesAreEvaluated() {
        PriceTracker tracker = tracker(10, game(1, "1145360", false, NOW), "LK");
        when(trackers.findWithLockById(10)).thenReturn(Optional.of(tracker));
        Price halfOff = new Price("USD", 2499, 1249, 50);

        recorder.recordResult(10, new PriceLookup.Priced(halfOff), NOW);

        verify(tracking).recordCheck(tracker, halfOff, NOW);
        // The event name makes a redelivered message evaluate as the same event, not a new one.
        verify(alerts).evaluateWatches(tracker, "check:" + NOW.toEpochMilli(), NOW);
    }

    @Test
    void aGameTheStoreNoLongerSellsIsRecordedAsHavingNoPrice() {
        PriceTracker tracker = tracker(10, game(1, "1145360", false, NOW), "LK");
        when(trackers.findWithLockById(10)).thenReturn(Optional.of(tracker));

        recorder.recordResult(10, new PriceLookup.NotFound(), NOW);

        verify(tracking).recordCheck(tracker, null, NOW);
    }

    @Test
    void aResultForATrackerStoppedOrDeletedWhileTheStoreWasAskedIsDropped() {
        PriceTracker idle = tracker(10, game(1, "1145360", false, NOW), "LK");
        idle.markIdle();
        when(trackers.findWithLockById(10)).thenReturn(Optional.of(idle));
        when(trackers.findWithLockById(11)).thenReturn(Optional.empty());

        recorder.recordResult(10, new PriceLookup.Priced(new Price("USD", 2499, 2499, 0)), NOW);
        recorder.recordResult(11, new PriceLookup.Priced(new Price("USD", 2499, 2499, 0)), NOW);

        verifyNoInteractions(tracking, alerts);
    }

    // ---------- recordFailure ----------

    @Test
    void eachFailureInARowWaitsTwiceAsLongBeforeTheNextTry() {
        PriceTracker tracker = tracker(10, game(1, "1145360", false, NOW), "LK");
        when(trackers.findWithLockById(10)).thenReturn(Optional.of(tracker));

        recorder.recordFailure(10, NOW);
        assertThat(tracker.getConsecutiveFailures()).isEqualTo(1);
        assertThat(tracker.getNextCheckAt()).isEqualTo(NOW.plus(Duration.ofMinutes(15)));

        recorder.recordFailure(10, NOW);
        assertThat(tracker.getConsecutiveFailures()).isEqualTo(2);
        assertThat(tracker.getNextCheckAt()).isEqualTo(NOW.plus(Duration.ofMinutes(30)));
    }

    // ---------- refreshDetails ----------

    @Test
    void whenAGameIsReleasedItsWatchesInEveryCountryAreEvaluatedAtOnce() {
        Game game = game(1, "2379780", true, NOW.minus(Duration.ofDays(2)));
        PriceTracker lk = tracker(10, game, "LK");
        PriceTracker us = tracker(11, game, "US");
        when(games.findWithLockById(1)).thenReturn(Optional.of(game));
        when(trackers.findWithLockByGameAndStatusOrderById(game, PriceTracker.Status.ACTIVE)).thenReturn(List.of(lk, us));

        recorder.refreshDetails(1, details("2379780", "Balatro", false, false), NOW);

        assertThat(game.isComingSoon()).isFalse();
        verify(alerts).evaluateWatches(lk, "details:" + NOW.toEpochMilli(), NOW);
        verify(alerts).evaluateWatches(us, "details:" + NOW.toEpochMilli(), NOW);
    }

    @Test
    void whenAGameBecomesFreeToPlayItsWatchesAreEvaluatedAtOnce() {
        Game game = game(1, "1172470", false, NOW.minus(Duration.ofDays(2)));
        PriceTracker lk = tracker(10, game, "LK");
        when(games.findWithLockById(1)).thenReturn(Optional.of(game));
        when(trackers.findWithLockByGameAndStatusOrderById(game, PriceTracker.Status.ACTIVE)).thenReturn(List.of(lk));

        recorder.refreshDetails(1, details("1172470", "Apex Legends", true, false), NOW);

        assertThat(game.isFree()).isTrue();
        verify(alerts).evaluateWatches(lk, "details:" + NOW.toEpochMilli(), NOW);
    }

    @Test
    void otherChangesToTheDetailsAreSavedWithoutEvaluatingWatches() {
        Game game = game(1, "1145360", false, NOW.minus(Duration.ofDays(2)));
        when(games.findWithLockById(1)).thenReturn(Optional.of(game));

        recorder.refreshDetails(1, details("1145360", "Hades (Anniversary Edition)", false, false), NOW);

        assertThat(game.getName()).isEqualTo("Hades (Anniversary Edition)");
        assertThat(game.getDetailsSyncedAt()).isEqualTo(NOW);
        verify(trackers, never()).findWithLockByGameAndStatusOrderById(any(), any());
        verifyNoInteractions(alerts);
    }

    @Test
    void detailsForAGameDeletedMeanwhileAreDropped() {
        when(games.findWithLockById(1)).thenReturn(Optional.empty());

        recorder.refreshDetails(1, details("1145360", "Hades", false, false), NOW);

        verifyNoInteractions(trackers, alerts);
    }

    // ---------- helpers ----------

    private static GameDetails details(String appId, String name, boolean free, boolean comingSoon) {
        return new GameDetails(Store.STEAM, appId, name, "game", null,
                "https://store.steampowered.com/app/" + appId + "/", free, comingSoon, null, null);
    }

    private static Game game(long id, String appId, boolean comingSoon, Instant syncedAt) {
        Game game = new Game(details(appId, "Hades", false, comingSoon), syncedAt);
        ReflectionTestUtils.setField(game, "id", id); // the database would set it on save
        return game;
    }

    private static PriceTracker tracker(long id, Game game, String country) {
        PriceTracker tracker = new PriceTracker(game, country, NOW);
        ReflectionTestUtils.setField(tracker, "id", id);
        return tracker;
    }
}
