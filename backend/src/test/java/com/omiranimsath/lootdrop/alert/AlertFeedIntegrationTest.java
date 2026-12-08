package com.omiranimsath.lootdrop.alert;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.omiranimsath.lootdrop.support.BrowserSession;
import com.omiranimsath.lootdrop.support.MailpitTestConfiguration;
import com.omiranimsath.lootdrop.support.PostgresTestConfiguration;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;
import org.testcontainers.containers.GenericContainer;
import tools.jackson.databind.json.JsonMapper;

/**
 * The alerts feed and the test alert, through real HTTP with cookies and CSRF, real PostgreSQL,
 * Mailpit for email and WireMock for Discord.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
@Import({PostgresTestConfiguration.class, MailpitTestConfiguration.class})
class AlertFeedIntegrationTest {

    private static final String PASSWORD = "correct horse battery";
    private static final String PAYLOAD = """
            {"gameId": null, "gameName": "Hades", "storeUrl": "https://store.steampowered.com/app/1145360/",
             "countryCode": "LK", "price": {"currency": "USD", "initialMinor": 2499, "finalMinor": 1249, "discountPercent": 50}}""";

    @RegisterExtension
    static final WireMockExtension discord = WireMockExtension.newInstance()
            .options(wireMockConfig().dynamicPort())
            .build();

    @DynamicPropertySource
    static void pointDiscordAtWireMock(DynamicPropertyRegistry registry) {
        registry.add("lootdrop.notifications.discord-base-url", discord::baseUrl);
    }

    @Autowired
    private RestTestClient client;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private NotificationRepository notifications;

    @Autowired
    private TransactionTemplate transaction;

    @Autowired
    private JsonMapper json;

    @Autowired
    @Qualifier("mailpit")
    private GenericContainer<?> mailpit;

    private long userId(String email) {
        return jdbc.sql("SELECT id FROM app_user WHERE email = ?").param(email).query(Long.class).single();
    }

    private void addNotification(long userId, String type, String channel, String eventKey, Instant createdAt,
            String status, int attempts) {
        transaction.executeWithoutResult(tx ->
                notifications.insertIfAbsent(userId, null, type, channel, PAYLOAD, eventKey, createdAt));
        jdbc.sql("UPDATE notification SET status = ?, attempts = ? WHERE event_key = ? AND channel = ?")
                .params(status, attempts, eventKey, channel).update();
    }

    private long emailsTo(String address, String subject) {
        String body = RestClient.create().get()
                .uri("http://" + mailpit.getHost() + ":" + mailpit.getMappedPort(MailpitTestConfiguration.API_PORT)
                        + "/api/v1/messages")
                .retrieve().body(String.class);
        return StreamSupport.stream(json.readTree(body).get("messages").spliterator(), false)
                .filter(message -> message.get("Subject").asString().equals(subject))
                .filter(message -> StreamSupport.stream(message.get("To").spliterator(), false)
                        .anyMatch(to -> to.get("Address").asString().equals(address)))
                .count();
    }

    @Test
    void theFeedShowsEachAlertOnceWithWhatHappenedOnEachChannel() {
        BrowserSession ann = BrowserSession.signedIn(client, "feed-ann@example.com", PASSWORD);
        long annId = userId("feed-ann@example.com");
        Instant earlier = Instant.parse("2026-12-01T10:00:00Z");
        addNotification(annId, "DISCOUNT_STARTED", "EMAIL", "feed:ann:1", earlier, "SENT", 1);
        addNotification(annId, "DISCOUNT_STARTED", "DISCORD", "feed:ann:1", earlier, "FAILED", 1);
        addNotification(annId, "FREE_TO_KEEP", "EMAIL", "feed:ann:2", earlier.plusSeconds(60), "PENDING", 2);
        // Someone else's alert never shows up in Ann's feed.
        BrowserSession.signedIn(client, "feed-bob@example.com", PASSWORD);
        addNotification(userId("feed-bob@example.com"), "DISCOUNT_STARTED", "EMAIL", "feed:bob:1", earlier, "SENT", 1);

        ann.get("/alerts?size=1").expectStatus().isOk().expectBody()
                .jsonPath("$.totalItems").isEqualTo(2)
                .jsonPath("$.totalPages").isEqualTo(2)
                .jsonPath("$.items[0].type").isEqualTo("FREE_TO_KEEP")
                .jsonPath("$.items[0].title").isEqualTo("Hades is free to keep")
                .jsonPath("$.items[0].deliveries[0].status").isEqualTo("PENDING")
                .jsonPath("$.items[0].deliveries[0].problem").isEqualTo("Sending failed; trying again.");

        ann.get("/alerts?page=1&size=1").expectStatus().isOk().expectBody()
                .jsonPath("$.items[0].type").isEqualTo("DISCOUNT_STARTED")
                .jsonPath("$.items[0].title").isEqualTo("Hades is 50% off")
                .jsonPath("$.items[0].text").isEqualTo("Now USD 12.49 (was USD 24.99) in the LK store.")
                // Saved before alerts had a lowest price: still shown, without it.
                .jsonPath("$.items[0].details.length()").isEqualTo(3)
                .jsonPath("$.items[0].details[0].label").isEqualTo("Was")
                .jsonPath("$.items[0].details[0].value").isEqualTo("USD 24.99")
                .jsonPath("$.items[0].details[2].value").isEqualTo("50% off")
                .jsonPath("$.items[0].storeUrl").isEqualTo("https://store.steampowered.com/app/1145360/")
                .jsonPath("$.items[0].deliveries.length()").isEqualTo(2)
                .jsonPath("$.items[0].deliveries[0].channel").isEqualTo("EMAIL")
                .jsonPath("$.items[0].deliveries[0].status").isEqualTo("SENT")
                .jsonPath("$.items[0].deliveries[0].problem").doesNotExist()
                .jsonPath("$.items[0].deliveries[1].channel").isEqualTo("DISCORD")
                .jsonPath("$.items[0].deliveries[1].status").isEqualTo("FAILED")
                .jsonPath("$.items[0].deliveries[1].problem")
                .isEqualTo("The Discord post could not be delivered. Check your webhook in settings.");
    }

    @Test
    void theFeedNeedsSignIn() {
        BrowserSession.open(client).get("/alerts").expectStatus().isUnauthorized();
    }

    @Test
    void aTestAlertGoesToEveryChannelOnceAMinute() {
        String path = "/api/webhooks/2001/cid-token";
        discord.stubFor(post(urlPathEqualTo(path)).willReturn(aResponse().withStatus(204)));
        BrowserSession cid = BrowserSession.signedIn(client, "test-cid@example.com", PASSWORD);
        cid.patchJson("/me", Map.of("discordWebhookUrl", "https://discord.com" + path)).expectStatus().isOk();

        cid.post("/me/test-notification").expectStatus().isOk().expectBody()
                .jsonPath("$.results.length()").isEqualTo(2)
                .jsonPath("$.results[0].channel").isEqualTo("EMAIL")
                .jsonPath("$.results[0].sent").isEqualTo(true)
                .jsonPath("$.results[1].channel").isEqualTo("DISCORD")
                .jsonPath("$.results[1].sent").isEqualTo(true);
        await().atMost(Duration.ofSeconds(10))
                .until(() -> emailsTo("test-cid@example.com", "Test alert from LootDrop") == 1);
        discord.verify(1, postRequestedFor(urlPathEqualTo(path)));

        // Asking again right away is refused, with how long to wait.
        cid.post("/me/test-notification").expectStatus().isEqualTo(429)
                .expectHeader().exists("Retry-After")
                .expectBody().jsonPath("$.code").isEqualTo("TOO_MANY_TEST_ALERTS");
        discord.verify(1, postRequestedFor(urlPathEqualTo(path)));
        // Test alerts aren't alerts: the feed stays empty.
        cid.get("/alerts").expectStatus().isOk().expectBody().jsonPath("$.totalItems").isEqualTo(0);
    }

    @Test
    void aFailedChannelIsReportedInWordsForTheUser() {
        String path = "/api/webhooks/2002/dee-token";
        discord.stubFor(post(urlPathEqualTo(path)).willReturn(aResponse().withStatus(404)));
        BrowserSession dee = BrowserSession.signedIn(client, "test-dee@example.com", PASSWORD);
        dee.patchJson("/me", Map.of("emailAlerts", false, "discordWebhookUrl", "https://discord.com" + path))
                .expectStatus().isOk();

        dee.post("/me/test-notification").expectStatus().isOk().expectBody()
                .jsonPath("$.results.length()").isEqualTo(1)
                .jsonPath("$.results[0].channel").isEqualTo("DISCORD")
                .jsonPath("$.results[0].sent").isEqualTo(false)
                .jsonPath("$.results[0].problem")
                .isEqualTo("Discord rejected the webhook. Check that it still exists, or save a new one.");
    }

    @Test
    void aTestAlertNeedsAChannel() {
        BrowserSession eve = BrowserSession.signedIn(client, "test-eve@example.com", PASSWORD);
        eve.patchJson("/me", Map.of("emailAlerts", false)).expectStatus().isOk();

        eve.post("/me/test-notification").expectStatus().isEqualTo(422)
                .expectBody().jsonPath("$.code").isEqualTo("NO_ALERT_CHANNELS");
    }
}
