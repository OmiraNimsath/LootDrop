package com.omiranimsath.lootdrop.check;

import static org.assertj.core.api.Assertions.assertThat;

import com.omiranimsath.lootdrop.game.Game;
import com.omiranimsath.lootdrop.game.GameRepository;
import com.omiranimsath.lootdrop.price.PriceTracker;
import com.omiranimsath.lootdrop.price.PriceTrackerRepository;
import com.omiranimsath.lootdrop.store.GameDetails;
import com.omiranimsath.lootdrop.store.Store;
import com.omiranimsath.lootdrop.support.PostgresTestConfiguration;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;

@DataJpaTest
@Import({PostgresTestConfiguration.class, PriceCheckPlanner.class})
class PriceCheckPlannerTest {

    private static final Instant NOW = Instant.now().truncatedTo(ChronoUnit.MICROS);
    private static final Duration LEASE = Duration.ofMinutes(15);

    @Autowired
    private PriceCheckPlanner planner;

    @Autowired
    private GameRepository games;

    @Autowired
    private PriceTrackerRepository trackers;

    @Autowired
    private TestEntityManager entityManager;

    private long tracker(String appId, String country, Instant nextCheckAt, boolean active) {
        Game game = games.save(new Game(new GameDetails(Store.STEAM, appId, "Game " + appId, "game", null,
                "https://store.steampowered.com/app/" + appId + "/", false, false, null, null), NOW));
        PriceTracker tracker = new PriceTracker(game, country, nextCheckAt);
        if (!active) {
            tracker.markIdle();
        }
        return Objects.requireNonNull(trackers.saveAndFlush(tracker).getId());
    }

    @Test
    void claimsOnlyActiveTrackersThatAreDue() {
        long newer = tracker("1", "LK", NOW.minus(Duration.ofMinutes(1)), true);
        long older = tracker("2", "US", NOW.minus(Duration.ofHours(1)), true);
        tracker("3", "LK", NOW.plus(Duration.ofMinutes(1)), true); // not due yet
        tracker("4", "LK", NOW.minus(Duration.ofHours(2)), false); // idle

        // UPDATE ... RETURNING gives rows in no particular order.
        assertThat(planner.claimDue(NOW, 10, LEASE))
                .containsExactlyInAnyOrder(new DueTracker(older, "US"), new DueTracker(newer, "LK"));
    }

    @Test
    void whenMoreAreDueThanTheLimitTheLongestWaitingGoFirst() {
        tracker("1", "LK", NOW.minus(Duration.ofMinutes(1)), true);
        long older = tracker("2", "US", NOW.minus(Duration.ofHours(1)), true);

        assertThat(planner.claimDue(NOW, 1, LEASE)).containsExactly(new DueTracker(older, "US"));
    }

    @Test
    void aClaimedTrackerIsNotClaimedAgainUntilTheLeaseRunsOut() {
        long id = tracker("1", "LK", NOW.minus(Duration.ofMinutes(1)), true);

        assertThat(planner.claimDue(NOW, 10, LEASE)).hasSize(1);
        assertThat(planner.claimDue(NOW.plus(Duration.ofMinutes(5)), 10, LEASE)).isEmpty();
        entityManager.clear();
        assertThat(trackers.findById(id).orElseThrow().getNextCheckAt()).isEqualTo(NOW.plus(LEASE));
        assertThat(planner.claimDue(NOW.plus(LEASE), 10, LEASE)).hasSize(1);
    }

    @Test
    void claimsAtMostTheLimit() {
        for (int i = 0; i < 5; i++) {
            tracker(Integer.toString(i), "LK", NOW.minus(Duration.ofMinutes(i + 1)), true);
        }

        assertThat(planner.claimDue(NOW, 3, LEASE)).hasSize(3);
        assertThat(planner.claimDue(NOW, 3, LEASE)).hasSize(2);
    }
}
