package com.omiranimsath.lootdrop.game;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.omiranimsath.lootdrop.store.Store;
import com.omiranimsath.lootdrop.support.PostgresTestConfiguration;
import com.omiranimsath.lootdrop.support.TestGames;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;

/**
 * Runs against PostgreSQL in Docker with the real Flyway migrations. Starting at all proves the
 * entities match the schema, because Hibernate validates them on startup. Each test runs in a
 * transaction that is rolled back afterwards, so tests don't see each other's rows.
 */
@DataJpaTest
@Import(PostgresTestConfiguration.class)
class GameRepositoryTest {

    private static final Instant SYNCED = Instant.parse("2026-12-06T08:00:00Z");

    @Autowired
    private GameRepository games;

    @Autowired
    private TestEntityManager entityManager;

    /** Writes pending changes and forgets the in-memory copies, so the next read comes from PostgreSQL. */
    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }

    @Test
    void savesAGameAndFindsItByStoreAndGameId() {
        games.save(new Game(TestGames.ELDEN_RING, SYNCED));
        flushAndClear();

        Game found = games.findByStoreAndStoreGameId(Store.STEAM, "1245620").orElseThrow();

        assertThat(found.getId()).isNotNull();
        assertThat(found.getName()).isEqualTo("ELDEN RING");
        assertThat(found.getHeaderImageUrl()).isEqualTo("https://cdn.example/1245620/header.jpg");
        assertThat(found.getReleaseDateText()).isEqualTo("24 Feb, 2022");
        assertThat(found.isFree()).isFalse();
        assertThat(found.getDetailsSyncedAt()).isEqualTo(SYNCED);
    }

    @Test
    void storesNullsAndBooleans() {
        games.save(new Game(TestGames.COUNTER_STRIKE_2, SYNCED));
        flushAndClear();

        Game found = games.findByStoreAndStoreGameId(Store.STEAM, "730").orElseThrow();

        assertThat(found.isFree()).isTrue();
        assertThat(found.getHeaderImageUrl()).isNull();
    }

    @Test
    void unknownGameIsEmpty() {
        assertThat(games.findByStoreAndStoreGameId(Store.STEAM, "1245620")).isEmpty();
    }

    @Test
    void theSameStoreGameCannotBeSavedTwice() {
        games.saveAndFlush(new Game(TestGames.ELDEN_RING, SYNCED));
        Game duplicate = new Game(TestGames.ELDEN_RING, SYNCED);

        assertThatThrownBy(() -> games.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("game_store_game_id_key");
    }
}
