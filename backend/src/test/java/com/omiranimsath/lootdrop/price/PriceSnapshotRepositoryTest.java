package com.omiranimsath.lootdrop.price;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.omiranimsath.lootdrop.game.Game;
import com.omiranimsath.lootdrop.game.GameRepository;
import com.omiranimsath.lootdrop.store.Price;
import com.omiranimsath.lootdrop.support.PostgresTestConfiguration;
import com.omiranimsath.lootdrop.support.TestGames;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;

@DataJpaTest
@Import(PostgresTestConfiguration.class)
class PriceSnapshotRepositoryTest {

    private static final Instant T0 = Instant.parse("2026-12-01T08:00:00Z");
    private static final Instant T1 = Instant.parse("2026-12-03T08:00:00Z");
    private static final Instant T2 = Instant.parse("2026-12-05T08:00:00Z");
    private static final Price FULL_PRICE = new Price("USD", 5999, 5999, 0);
    private static final Price ON_SALE = new Price("USD", 5999, 2999, 50);

    @Autowired
    private PriceSnapshotRepository snapshots;

    @Autowired
    private GameRepository games;

    @Autowired
    private TestEntityManager entityManager;

    private Game game;

    @BeforeEach
    void saveAGame() {
        game = games.saveAndFlush(new Game(TestGames.ELDEN_RING, T0));
    }

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }

    @Test
    void historyComesBackOldestFirstIncludingTimesWithNoPrice() {
        // Saved out of order on purpose: the query, not the insert order, decides the order.
        snapshots.saveAll(List.of(
                new PriceSnapshot(game, "LK", null, T2),
                new PriceSnapshot(game, "LK", FULL_PRICE, T0),
                new PriceSnapshot(game, "LK", ON_SALE, T1)));
        flushAndClear();

        List<PriceSnapshot> history = snapshots.findByGameAndCountryCodeOrderByRecordedAtAsc(game, "LK");

        assertThat(history).extracting(PriceSnapshot::getRecordedAt).containsExactly(T0, T1, T2);
        assertThat(history).extracting(PriceSnapshot::getPrice).containsExactly(FULL_PRICE, ON_SALE, null);
        assertThat(history).extracting(PriceSnapshot::isAvailable).containsExactly(true, true, false);
    }

    @Test
    void historyIsKeptSeparatelyForEachCountry() {
        snapshots.save(new PriceSnapshot(game, "LK", FULL_PRICE, T0));
        snapshots.save(new PriceSnapshot(game, "US", ON_SALE, T1));
        flushAndClear();

        assertThat(snapshots.findByGameAndCountryCodeOrderByRecordedAtAsc(game, "LK"))
                .extracting(PriceSnapshot::getPrice)
                .containsExactly(FULL_PRICE);
    }

    @Test
    void theDatabaseRejectsAPartlyFilledPrice() {
        // Java can't build half a Price, so write the row with plain SQL to test the database's own rule.
        var insert = entityManager.getEntityManager().createNativeQuery("""
                INSERT INTO price_snapshot (game_id, country_code, currency, recorded_at)
                VALUES (:gameId, 'LK', 'USD', now())""")
                .setParameter("gameId", game.getId());

        assertThatThrownBy(insert::executeUpdate).hasMessageContaining("price_snapshot_price_check");
    }

    @Test
    void theDatabaseRejectsACurrencyThatIsNotThreeUpperCaseLetters() {
        PriceSnapshot lowerCase = new PriceSnapshot(game, "LK", new Price("usd", 5999, 5999, 0), T0);

        assertThatThrownBy(() -> snapshots.saveAndFlush(lowerCase))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("price_snapshot_price_check");
    }
}
