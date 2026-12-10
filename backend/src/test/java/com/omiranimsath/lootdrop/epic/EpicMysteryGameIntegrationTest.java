package com.omiranimsath.lootdrop.epic;

import static org.assertj.core.api.Assertions.assertThat;

import com.omiranimsath.lootdrop.support.BrowserSession;
import com.omiranimsath.lootdrop.support.Fixtures;
import com.omiranimsath.lootdrop.support.PostgresTestConfiguration;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.client.RestTestClient;
import tools.jackson.databind.json.JsonMapper;

/**
 * Epic's holiday "mystery games", from two recordings of the live feed: on 6 Dec "Mystery Game 1"
 * is a teaser coming next; on 10 Dec Epic has renamed that same offer to the real game. The
 * revealed game is announced once, the next teaser isn't.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
@Import({PostgresTestConfiguration.class, EpicMysteryGameIntegrationTest.AfterTheReveal.class})
class EpicMysteryGameIntegrationTest {

    /** The page judges "free now" after the last read of the test. */
    @TestConfiguration
    static class AfterTheReveal {
        @Bean
        Clock clock() {
            return Clock.fixed(REVEALED.plusSeconds(4 * 3600), ZoneOffset.UTC);
        }
    }

    private static final String PASSWORD = "correct horse battery";
    private static final Instant TEASED = Instant.parse("2026-12-06T15:30:00Z");
    private static final Instant REVEALED = Instant.parse("2026-12-10T16:11:00Z");

    @Autowired
    private RestTestClient client;

    @Autowired
    private EpicSyncService sync;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private JsonMapper json;

    private EpicFeed feed(String fixture, Instant at) {
        return EpicFeedParser.parse(json.readTree(Fixtures.read("epic/" + fixture)), at);
    }

    /** The channels a user got an Epic alert on for a game, in order. */
    private List<String> epicAlerts(String email, String title) {
        return jdbc.sql("""
                        SELECT n.channel FROM notification n JOIN app_user u ON u.id = n.user_id
                        WHERE n.type = 'EPIC_FREE_GAME' AND u.email = :email AND n.payload::text LIKE :title
                        ORDER BY n.channel""")
                .param("email", email)
                .param("title", "%" + title + "%")
                .query(String.class).list();
    }

    private void wantsEpicAlerts(String email, String webhook) {
        BrowserSession.signedIn(client, email, PASSWORD)
                .patchJson("/me", Map.of("epicAlerts", true, "discordWebhookUrl", webhook))
                .expectStatus().isOk();
    }

    @Test
    void theRevealedGameIsAnnouncedOnceAndTheNextTeaserIsNot() {
        wantsEpicAlerts("mystery-ann@example.com", "https://discord.com/api/webhooks/1/ann");

        // 6 Dec: Strange Antiquities is free, "Mystery Game 1" is coming next.
        sync.sync(feed("free-games-promotions-lk.json", TEASED), TEASED);
        assertThat(epicAlerts("mystery-ann@example.com", "Mystery Game")).isEmpty();

        // 10 Dec: the same offer, now Skull and Bones, is free; "Mystery Game 2" is coming next.
        EpicSyncService.SyncResult reveal = sync.sync(feed("free-games-promotions-lk-revealed.json", REVEALED), REVEALED);
        assertThat(reveal.announced()).isEqualTo(1);
        assertThat(epicAlerts("mystery-ann@example.com", "Skull and Bones Deluxe Edition"))
                .containsExactly("DISCORD", "EMAIL");
        assertThat(epicAlerts("mystery-ann@example.com", "Mystery Game")).isEmpty();

        // Three hours later the feed says the same: nothing new is announced.
        Instant later = REVEALED.plusSeconds(3 * 3600);
        assertThat(sync.sync(feed("free-games-promotions-lk-revealed.json", later), later).announced()).isZero();
        assertThat(epicAlerts("mystery-ann@example.com", "Skull and Bones Deluxe Edition")).hasSize(2);

        // The page shows the real game, with no "mystery game" label, and the next teaser.
        BrowserSession.open(client).get("/epic/free-games").expectStatus().isOk().expectBody()
                .jsonPath("$.freeNow.length()").isEqualTo(1)
                .jsonPath("$.freeNow[0].title").isEqualTo("Skull and Bones Deluxe Edition")
                .jsonPath("$.freeNow[0].teaser").isEqualTo(false)
                .jsonPath("$.freeNow[0].storeUrl").isEqualTo("https://store.epicgames.com/en-US/p/skull-and-bones--deluxe-edition")
                .jsonPath("$.comingNext.length()").isEqualTo(1)
                .jsonPath("$.comingNext[0].title").isEqualTo("Mystery Game 2 - Holiday Sale 2026")
                .jsonPath("$.comingNext[0].teaser").isEqualTo(true);
    }

    @Test
    void aTeaserThatIsAlreadyFreeIsAnnouncedWhenEpicRevealsIt() {
        wantsEpicAlerts("mystery-bob@example.com", "https://discord.com/api/webhooks/2/bob");
        Instant first = Instant.parse("2026-11-20T16:05:00Z");
        Instant second = first.plusSeconds(3 * 3600);
        Instant starts = Instant.parse("2026-11-20T16:00:00Z");
        Instant ends = Instant.parse("2026-11-21T16:00:00Z");

        // Free, but Epic hasn't said what it is yet: nothing to announce.
        EpicPromotion teaser = new EpicPromotion("vault:offer-9", "Mystery Game 9", "OTHERS", null,
                EpicFeedParser.FREE_GAMES_PAGE, null, null, starts, ends);
        assertThat(sync.sync(new EpicFeed(List.of(teaser), List.of()), first).announced()).isZero();

        // The next read has the real game: it is announced then.
        EpicPromotion revealed = new EpicPromotion("vault:offer-9", "Some Real Game", "OTHERS", null,
                EpicFeedParser.STORE_PAGE + "some-real-game", null, null, starts, ends);
        assertThat(sync.sync(new EpicFeed(List.of(revealed), List.of()), second).announced()).isEqualTo(1);
        assertThat(epicAlerts("mystery-bob@example.com", "Some Real Game")).containsExactly("DISCORD", "EMAIL");
    }
}
