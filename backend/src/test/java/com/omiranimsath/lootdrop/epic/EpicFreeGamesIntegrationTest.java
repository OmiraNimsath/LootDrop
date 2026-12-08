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
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.client.RestTestClient;
import tools.jackson.databind.json.JsonMapper;

/**
 * Epic free games end to end, from the recorded live feed: saving it, announcing a newly free
 * game once to the users who want Epic alerts, and the public endpoint. The feed is a moment in
 * time, so the test runs it at that moment instead of now.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
@Import({PostgresTestConfiguration.class, EpicFreeGamesIntegrationTest.AtRecordingTime.class})
class EpicFreeGamesIntegrationTest {

    /** The page judges "free now" at the time the feed was recorded, so this test doesn't expire. */
    @TestConfiguration
    static class AtRecordingTime {
        @Bean
        Clock clock() {
            return Clock.fixed(RECORDED.plusSeconds(3 * 3600), ZoneOffset.UTC);
        }
    }

    private static final String PASSWORD = "correct horse battery";
    private static final Instant RECORDED = Instant.parse("2026-12-06T15:30:00Z");

    @Autowired
    private RestTestClient client;

    @Autowired
    private EpicSyncService sync;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private JsonMapper json;

    private EpicFeed liveFeed() {
        return EpicFeedParser.parse(json.readTree(Fixtures.read("epic/free-games-promotions-lk.json")), RECORDED);
    }

    private List<String> epicNotifications() {
        return jdbc.sql("""
                        SELECT u.email || ' ' || n.channel FROM notification n JOIN app_user u ON u.id = n.user_id
                        WHERE n.type = 'EPIC_FREE_GAME' ORDER BY u.email, n.channel""")
                .query(String.class).list();
    }

    @Test
    void aNewFreeGameIsAnnouncedOnceToTheUsersWhoWantEpicAlerts() {
        // Ann wants Epic alerts by email and Discord; Bob only by Discord; Cid doesn't want them.
        BrowserSession.signedIn(client, "epic-ann@example.com", PASSWORD)
                .patchJson("/me", Map.of("epicAlerts", true, "discordWebhookUrl", "https://discord.com/api/webhooks/1/ann"))
                .expectStatus().isOk();
        BrowserSession.signedIn(client, "epic-bob@example.com", PASSWORD)
                .patchJson("/me", Map.of("epicAlerts", true, "emailAlerts", false,
                        "discordWebhookUrl", "https://discord.com/api/webhooks/2/bob"))
                .expectStatus().isOk();
        BrowserSession.signedIn(client, "epic-cid@example.com", PASSWORD);

        EpicSyncService.SyncResult first = sync.sync(liveFeed(), RECORDED);

        assertThat(first.freeNow()).isEqualTo(1);
        assertThat(first.comingNext()).isEqualTo(1);
        assertThat(first.announced()).isEqualTo(1); // the mystery-game teaser isn't announced
        assertThat(epicNotifications()).containsExactly(
                "epic-ann@example.com DISCORD", "epic-ann@example.com EMAIL", "epic-bob@example.com DISCORD");
        String payload = jdbc.sql("SELECT payload::text FROM notification WHERE type = 'EPIC_FREE_GAME' LIMIT 1")
                .query(String.class).single();
        assertThat(payload).contains("Strange Antiquities", "\"endsAt\": \"2026-12-10T16:00:00Z\"");

        // Three hours later the feed says the same: nothing new is announced.
        EpicSyncService.SyncResult second = sync.sync(liveFeed(), RECORDED.plusSeconds(3 * 3600));
        assertThat(second.announced()).isZero();
        assertThat(epicNotifications()).hasSize(3);

        // The public page shows the latest read, to anyone.
        BrowserSession.open(client).get("/epic/free-games").expectStatus().isOk().expectBody()
                .jsonPath("$.freeNow.length()").isEqualTo(1)
                .jsonPath("$.freeNow[0].title").isEqualTo("Strange Antiquities")
                .jsonPath("$.freeNow[0].storeUrl").isEqualTo("https://store.epicgames.com/en-US/p/strange-antiquities-e37660")
                .jsonPath("$.freeNow[0].normalPrice.amountMinor").isEqualTo(839)
                .jsonPath("$.freeNow[0].endsAt").isEqualTo("2026-12-10T16:00:00Z")
                .jsonPath("$.comingNext.length()").isEqualTo(1)
                .jsonPath("$.comingNext[0].teaser").isEqualTo(true)
                .jsonPath("$.checkedAt").isEqualTo("2026-12-06T18:30:00Z");
    }
}
