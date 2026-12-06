package com.omiranimsath.lootdrop.price;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.omiranimsath.lootdrop.game.Game;
import com.omiranimsath.lootdrop.game.GameRepository;
import com.omiranimsath.lootdrop.price.PriceTracker.Status;
import com.omiranimsath.lootdrop.store.Price;
import com.omiranimsath.lootdrop.support.PostgresTestConfiguration;
import com.omiranimsath.lootdrop.support.TestGames;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;

@DataJpaTest
@Import(PostgresTestConfiguration.class)
class PriceTrackerRepositoryTest {

    private static final Instant T0 = Instant.parse("2026-12-06T08:00:00Z");
    private static final Instant T1 = Instant.parse("2026-12-06T09:00:00Z");
    private static final Instant T2 = Instant.parse("2026-12-06T10:00:00Z");
    private static final Price ON_SALE = new Price("USD", 5999, 2999, 50);

    @Autowired
    private PriceTrackerRepository trackers;

    @Autowired
    private GameRepository games;

    @Autowired
    private TestEntityManager entityManager;

    private Game game;

    @BeforeEach
    void saveAGame() {
        game = games.save(new Game(TestGames.ELDEN_RING, T0));
    }

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }

    @Test
    void aNewTrackerIsActiveAndNotCheckedYet() {
        trackers.save(new PriceTracker(game, "LK", T0));
        flushAndClear();

        PriceTracker found = trackers.findByGameAndCountryCode(game, "LK").orElseThrow();

        assertThat(found.getStatus()).isEqualTo(Status.ACTIVE);
        assertThat(found.getNextCheckAt()).isEqualTo(T0);
        assertThat(found.getLastCheckedAt()).isNull();
        assertThat(found.getLastPrice()).isNull();
        assertThat(found.getConsecutiveFailures()).isZero();
        assertThat(found.getGame().getName()).isEqualTo("ELDEN RING");
    }

    @Test
    void aCheckStoresTheLastPriceAndTheNextCheckTime() {
        PriceTracker tracker = trackers.save(new PriceTracker(game, "LK", T0));
        tracker.recordCheck(ON_SALE, T1, T2);
        flushAndClear();

        PriceTracker found = trackers.findById(tracker.getId()).orElseThrow();

        assertThat(found.getLastPrice()).isEqualTo(ON_SALE);
        assertThat(found.getLastCheckedAt()).isEqualTo(T1);
        assertThat(found.getNextCheckAt()).isEqualTo(T2);
    }

    @Test
    void aCheckWithNoPriceClearsTheLastPrice() {
        PriceTracker tracker = trackers.save(new PriceTracker(game, "LK", T0));
        tracker.recordCheck(ON_SALE, T0, T1);
        entityManager.flush();
        tracker.recordCheck(null, T1, T2);
        flushAndClear();

        PriceTracker found = trackers.findById(tracker.getId()).orElseThrow();

        assertThat(found.getLastPrice()).isNull();
        assertThat(found.getLastCheckedAt()).isEqualTo(T1);
    }

    @Test
    void eachCountryHasItsOwnTracker() {
        trackers.save(new PriceTracker(game, "LK", T0));
        trackers.save(new PriceTracker(game, "US", T0));
        flushAndClear();

        assertThat(trackers.findByGameAndCountryCode(game, "US")).isPresent();
        assertThat(trackers.findByGameAndCountryCode(game, "GB")).isEmpty();
    }

    @Test
    void thereIsOnlyOneTrackerPerGameAndCountry() {
        trackers.saveAndFlush(new PriceTracker(game, "LK", T0));
        PriceTracker duplicate = new PriceTracker(game, "LK", T1);

        assertThatThrownBy(() -> trackers.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("price_tracker_game_country_key");
    }

    @Test
    void theCountryCodeMustBeTwoUpperCaseLetters() {
        PriceTracker lowerCase = new PriceTracker(game, "lk", T0);

        assertThatThrownBy(() -> trackers.saveAndFlush(lowerCase))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("price_tracker_country_code_check");
    }
}
