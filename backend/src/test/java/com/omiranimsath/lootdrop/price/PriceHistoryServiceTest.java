package com.omiranimsath.lootdrop.price;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.omiranimsath.lootdrop.game.Game;
import com.omiranimsath.lootdrop.game.GameRepository;
import com.omiranimsath.lootdrop.game.UnknownGameException;
import com.omiranimsath.lootdrop.store.Price;
import com.omiranimsath.lootdrop.support.PostgresTestConfiguration;
import com.omiranimsath.lootdrop.support.TestGames;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;

@DataJpaTest
@Import({PostgresTestConfiguration.class, PriceHistoryService.class})
class PriceHistoryServiceTest {

    private static final Instant NOW = Instant.now().truncatedTo(ChronoUnit.MICROS);
    private static final Price LKR_OLD = new Price("LKR", 100, 100, 0);
    private static final Price FULL = new Price("USD", 5999, 5999, 0);
    private static final Price HALF = new Price("USD", 5999, 2999, 50);
    private static final Price LOWEST = new Price("USD", 5999, 1999, 66);

    @Autowired
    private PriceHistoryService service;

    @Autowired
    private GameRepository games;

    @Autowired
    private PriceSnapshotRepository snapshots;

    @Autowired
    private PriceTrackerRepository trackers;

    @Autowired
    private TestEntityManager entityManager;

    private Game game;

    @BeforeEach
    void recordAHistory() {
        game = games.save(new Game(TestGames.ELDEN_RING, NOW));
        // Years ago Steam priced this region in rupees; a tiny number of minor units, but not comparable.
        point(500, LKR_OLD);
        point(400, FULL);
        point(100, HALF);
        point(60, null); // taken off sale for a while
        point(20, LOWEST);
        point(5, FULL);
        PriceTracker tracker = trackers.save(new PriceTracker(game, "LK", NOW));
        tracker.recordCheck(FULL, NOW.minus(Duration.ofHours(1)), NOW.plus(Duration.ofHours(5)));
        entityManager.flush();
        entityManager.clear();
    }

    private void point(int daysAgo, @Nullable Price price) {
        snapshots.save(new PriceSnapshot(game, "LK", price, NOW.minus(Duration.ofDays(daysAgo))));
    }

    private long gameId() {
        return Objects.requireNonNull(game.getId());
    }

    @Test
    void aRangeStartsWithThePriceInEffectAtItsStart() {
        PriceHistory last30Days = service.history(gameId(), "LK", PriceRange.DAYS_30);

        // The game was off sale 30 days ago (since day 60), so the chart starts there.
        assertThat(last30Days.points()).extracting(PriceSnapshot::getPrice).containsExactly(null, LOWEST, FULL);
        assertThat(last30Days.points().getFirst().getRecordedAt()).isEqualTo(NOW.minus(Duration.ofDays(60)));
    }

    @Test
    void longerRangesReachFurtherBack() {
        assertThat(service.history(gameId(), "LK", PriceRange.DAYS_90).points())
                .extracting(PriceSnapshot::getPrice).containsExactly(HALF, null, LOWEST, FULL);
        assertThat(service.history(gameId(), "LK", PriceRange.YEAR_1).points())
                .extracting(PriceSnapshot::getPrice).containsExactly(FULL, HALF, null, LOWEST, FULL);
        assertThat(service.history(gameId(), "LK", PriceRange.ALL).points())
                .extracting(PriceSnapshot::getPrice).containsExactly(LKR_OLD, FULL, HALF, null, LOWEST, FULL);
    }

    @Test
    void theLowestPriceIsInTheCurrencyTheGameIsSoldInNow() {
        PriceHistory history = service.history(gameId(), "LK", PriceRange.DAYS_30);

        // LKR 1.00 is "less" than USD 19.99 only as a number; it must not win.
        assertThat(history.lowest()).isNotNull()
                .satisfies(lowest -> assertThat(lowest.getPrice()).isEqualTo(LOWEST));
    }

    @Test
    void includesWhenTheStoreWasLastAsked() {
        assertThat(service.history(gameId(), "LK", PriceRange.DAYS_30).lastCheckedAt())
                .isEqualTo(NOW.minus(Duration.ofHours(1)));
    }

    @Test
    void aCountryNobodyWatchesInHasNoHistory() {
        PriceHistory history = service.history(gameId(), "US", PriceRange.ALL);

        assertThat(history.points()).isEmpty();
        assertThat(history.lowest()).isNull();
        assertThat(history.lastCheckedAt()).isNull();
    }

    @Test
    void anUnknownGameIsReported() {
        assertThatThrownBy(() -> service.history(gameId() + 1000, "LK", PriceRange.ALL))
                .isInstanceOf(UnknownGameException.class);
    }

    @Test
    void rangeLabelsMatchTheApi() {
        assertThat(PriceRange.fromLabel("30d")).isEqualTo(PriceRange.DAYS_30);
        assertThat(PriceRange.fromLabel("all").startBefore(NOW)).isNull();
        assertThat(PriceRange.fromLabel("1y").startBefore(NOW)).isEqualTo(NOW.minus(Duration.ofDays(365)));
    }
}
