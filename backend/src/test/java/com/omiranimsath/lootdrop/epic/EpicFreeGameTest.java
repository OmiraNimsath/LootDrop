package com.omiranimsath.lootdrop.epic;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class EpicFreeGameTest {

    private static EpicFreeGame game(String title, String offerType, String storeUrl) {
        return new EpicFreeGame(1, "ns:offer", title, offerType, null, storeUrl, null, null,
                Instant.parse("2026-12-10T16:00:00Z"), Instant.parse("2026-12-17T16:00:00Z"), null);
    }

    @Test
    void aMysteryGameIsATeaserWhileItHasNoStorePage() {
        assertThat(game("Mystery Game 1 - Holiday Sale 2026", "OTHERS", EpicFeedParser.FREE_GAMES_PAGE).isTeaser())
                .isTrue();
    }

    @Test
    void onceRevealedItIsAGameLikeAnyOtherAlthoughEpicKeepsItAsOthers() {
        assertThat(game("Skull and Bones Deluxe Edition", "OTHERS",
                EpicFeedParser.STORE_PAGE + "skull-and-bones--deluxe-edition").isTeaser()).isFalse();
    }

    @Test
    void anOrdinaryGameIsNeverATeaserEvenWithoutAStorePage() {
        assertThat(game("Strange Antiquities", "BASE_GAME", EpicFeedParser.FREE_GAMES_PAGE).isTeaser()).isFalse();
    }
}
