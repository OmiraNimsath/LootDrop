package com.omiranimsath.lootdrop.game;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.omiranimsath.lootdrop.store.GameDetails;
import com.omiranimsath.lootdrop.store.Store;
import com.omiranimsath.lootdrop.support.TestGames;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class GameTest {

    private static final Instant SYNCED = Instant.parse("2026-12-06T08:00:00Z");
    private static final Instant LATER = Instant.parse("2026-12-07T08:00:00Z");

    @Test
    void copiesTheStoresDetails() {
        Game game = new Game(TestGames.ELDEN_RING, SYNCED);

        assertThat(game.getId()).isNull();
        assertThat(game.getStore()).isEqualTo(Store.STEAM);
        assertThat(game.getStoreGameId()).isEqualTo("1245620");
        assertThat(game.getName()).isEqualTo("ELDEN RING");
        assertThat(game.getHeaderImageUrl()).isEqualTo("https://cdn.example/1245620/header.jpg");
        assertThat(game.getStoreUrl()).isEqualTo("https://store.steampowered.com/app/1245620/");
        assertThat(game.isFree()).isFalse();
        assertThat(game.isComingSoon()).isFalse();
        assertThat(game.getReleaseDateText()).isEqualTo("24 Feb, 2022");
        assertThat(game.getDetailsSyncedAt()).isEqualTo(SYNCED);
    }

    @Test
    void updateDetailsRefreshesEverythingButTheIdentity() {
        Game game = new Game(TestGames.ELDEN_RING, SYNCED);
        GameDetails renamed = new GameDetails(Store.STEAM, "1245620", "ELDEN RING (renamed)", "game",
                null, "https://store.steampowered.com/app/1245620/", false, true, null, null);

        game.updateDetails(renamed, LATER);

        assertThat(game.getName()).isEqualTo("ELDEN RING (renamed)");
        assertThat(game.getHeaderImageUrl()).isNull();
        assertThat(game.isComingSoon()).isTrue();
        assertThat(game.getReleaseDateText()).isNull();
        assertThat(game.getDetailsSyncedAt()).isEqualTo(LATER);
    }

    @Test
    void updateDetailsRejectsDetailsOfAnotherGame() {
        Game game = new Game(TestGames.ELDEN_RING, SYNCED);

        assertThatThrownBy(() -> game.updateDetails(TestGames.COUNTER_STRIKE_2, LATER))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(game.getName()).isEqualTo("ELDEN RING");
    }
}
