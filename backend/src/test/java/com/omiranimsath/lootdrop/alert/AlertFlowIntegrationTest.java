package com.omiranimsath.lootdrop.alert;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static com.github.tomakehurst.wiremock.stubbing.Scenario.STARTED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.omiranimsath.lootdrop.account.AccountService;
import com.omiranimsath.lootdrop.account.SettingsChange;
import com.omiranimsath.lootdrop.check.PriceCheckScheduler;
import com.omiranimsath.lootdrop.store.GameDetails;
import com.omiranimsath.lootdrop.store.Price;
import com.omiranimsath.lootdrop.store.Store;
import com.omiranimsath.lootdrop.support.ElasticMqTestConfiguration;
import com.omiranimsath.lootdrop.support.MailpitTestConfiguration;
import com.omiranimsath.lootdrop.support.PostgresTestConfiguration;
import com.omiranimsath.lootdrop.watch.Watch;
import com.omiranimsath.lootdrop.watch.WatchRules;
import com.omiranimsath.lootdrop.watch.WatchService;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClient;
import org.testcontainers.containers.GenericContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Alerts end to end, the way they run in production: a price check finds a sale, the rule fires,
 * the alert goes into the outbox in the same transaction, the relay puts it on SQS (ElasticMQ),
 * and the notifier sends it by email (to Mailpit) and to Discord (WireMock).
 */
@SpringBootTest(webEnvironment = WebEnvironment.MOCK, properties = {
        "lootdrop.prices.schedule-initial-delay=1h",
        "lootdrop.aws.queues.retry-delay=0s",
        "lootdrop.notifications.relay-delay=200ms",
        "lootdrop.notifications.relay-initial-delay=0s"})
@ActiveProfiles("worker")
@Import({PostgresTestConfiguration.class, ElasticMqTestConfiguration.class, MailpitTestConfiguration.class})
class AlertFlowIntegrationTest {

    private static final WatchRules ANY_DISCOUNT = new WatchRules(true, null, null, false, false);
    private static final Duration WAIT = Duration.ofSeconds(30);
    private static final String FULL_PRICE = """
            { "currency": "USD", "initial": 5999, "final": 5999, "discount_percent": 0, "final_formatted": "$59.99" }""";
    private static final String HALF_PRICE = """
            { "currency": "USD", "initial": 5999, "final": 2999, "discount_percent": 50, "final_formatted": "$29.99" }""";

    @RegisterExtension
    static final WireMockExtension steam = WireMockExtension.newInstance()
            .options(wireMockConfig().dynamicPort())
            .build();

    @RegisterExtension
    static final WireMockExtension discord = WireMockExtension.newInstance()
            .options(wireMockConfig().dynamicPort())
            .build();

    @DynamicPropertySource
    static void pointStoresAtWireMock(DynamicPropertyRegistry registry) {
        registry.add("lootdrop.steam.base-url", steam::baseUrl);
        registry.add("lootdrop.steam.rate-limit.period", () -> "1ms");
        registry.add("lootdrop.notifications.discord-base-url", discord::baseUrl);
    }

    @Autowired
    private AccountService accounts;

    @Autowired
    private WatchService watches;

    @Autowired
    private PriceCheckScheduler scheduler;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private AlertFeedService feed;

    @Autowired
    private JsonMapper json;

    @Autowired
    @Qualifier("mailpit")
    private GenericContainer<?> mailpit;

    @Autowired
    private MeterRegistry meters;

    /** The CloudWatch metric lootdrop.alerts.sent or .failed for one channel. */
    private double alerts(String outcome, String channel) {
        Counter found = meters.find("lootdrop.alerts." + outcome).tag("channel", channel).counter();
        return found == null ? 0 : found.count();
    }

    /** A user with email alerts on or off and a Discord webhook, watching a game at full price. */
    private Watch watch(String email, boolean emailAlerts, String webhookPath, String appId) {
        long userId = Objects.requireNonNull(accounts.register(email, "correct horse battery", "Tester").getId());
        accounts.updateSettings(userId, new SettingsChange(null, null, emailAlerts, null,
                "https://discord.com" + webhookPath));
        GameDetails game = new GameDetails(Store.STEAM, appId, "Game " + appId, "game", null,
                "https://store.steampowered.com/app/" + appId + "/", false, false, null, new Price("USD", 5999, 5999, 0));
        return watches.create(userId, game, "LK", ANY_DISCOUNT);
    }

    /** Runs one price check of the watched game through the queue, with Steam answering this price. */
    private void check(Watch watch, String appId, String priceOverview) {
        steam.stubFor(get(urlPathEqualTo("/api/appdetails"))
                .withQueryParam("appids", equalTo(appId))
                .withQueryParam("filters", equalTo("price_overview"))
                .willReturn(okJson("""
                        { "%s": { "success": true, "data": { "price_overview": %s } } }""".formatted(appId, priceOverview))));
        Instant before = lastCheckedAt(watch);
        jdbc.sql("UPDATE price_tracker SET next_check_at = now() - interval '1 minute' WHERE id = ?")
                .param(watch.getTracker().getId()).update();
        scheduler.queueDueChecks();
        await().atMost(WAIT).until(() -> lastCheckedAt(watch).isAfter(before));
    }

    private Instant lastCheckedAt(Watch watch) {
        return jdbc.sql("SELECT last_checked_at FROM price_tracker WHERE id = ?")
                .param(watch.getTracker().getId()).query(OffsetDateTime.class).single().toInstant();
    }

    private List<String> notifications(Watch watch) {
        return jdbc.sql("SELECT channel || ' ' || status || ' ' || attempts FROM notification WHERE watch_id = ? ORDER BY id")
                .param(watch.getId()).query(String.class).list();
    }

    /** Subjects of the emails Mailpit received for this address. */
    private List<String> emailsTo(String address) {
        String body = RestClient.create().get()
                .uri("http://" + mailpit.getHost() + ":" + mailpit.getMappedPort(MailpitTestConfiguration.API_PORT)
                        + "/api/v1/messages")
                .retrieve().body(String.class);
        return StreamSupport.stream(json.readTree(body).get("messages").spliterator(), false)
                .filter(message -> StreamSupport.stream(message.get("To").spliterator(), false)
                        .map(to -> to.get("Address").asString()).anyMatch(address::equals))
                .map(message -> message.get("Subject").asString())
                .toList();
    }

    private static int discordPosts(String webhookPath) {
        return discord.findAll(postRequestedFor(urlPathEqualTo(webhookPath))).size();
    }

    @Test
    void sendsExactlyOneAlertPerSaleByEmailAndDiscord() {
        String path = "/api/webhooks/1001/ann-token";
        discord.stubFor(post(urlPathEqualTo(path)).willReturn(aResponse().withStatus(204)));
        Watch watch = watch("alert-ann@example.com", true, path, "1245620");
        double emailsBefore = alerts("sent", "EMAIL");
        double postsBefore = alerts("sent", "DISCORD");

        // A sale starts: one email and one Discord post.
        check(watch, "1245620", HALF_PRICE);
        await().atMost(WAIT).until(() -> notifications(watch).equals(List.of("EMAIL SENT 1", "DISCORD SENT 1")));
        assertThat(emailsTo("alert-ann@example.com")).containsExactly("Game 1245620 is 50% off");
        assertThat(alerts("sent", "EMAIL")).isGreaterThan(emailsBefore);
        assertThat(alerts("sent", "DISCORD")).isGreaterThan(postsBefore);
        assertThat(discordPosts(path)).isEqualTo(1);
        // The game page lists this watch's alerts: this one, once, and none for a watch of nobody's.
        assertThat(feed.feed(watch.getUserId(), watch.getId(), 0, 10).getContent())
                .extracting(AlertFeedService.AlertEvent::type).containsExactly(NotificationType.DISCOUNT_STARTED);
        assertThat(feed.feed(watch.getUserId(), watch.getId() + 1000, 0, 10).getTotalElements()).isZero();
        // The embed shows the lowest price LootDrop recorded, which is this one.
        discord.verify(postRequestedFor(urlPathEqualTo(path))
                .withRequestBody(matchingJsonPath("$.embeds[0].fields[3].name", equalTo("Lowest tracked")))
                .withRequestBody(matchingJsonPath("$.embeds[0].fields[3].value", equalTo("USD 29.99 (now)"))));

        // The same sale at the next check, then the sale ends: nothing new.
        check(watch, "1245620", HALF_PRICE);
        check(watch, "1245620", FULL_PRICE);
        assertThat(notifications(watch)).hasSize(2);

        // The next sale alerts again.
        check(watch, "1245620", HALF_PRICE);
        await().atMost(WAIT).until(() -> notifications(watch).size() == 4
                && notifications(watch).stream().allMatch(row -> row.contains("SENT")));
        assertThat(emailsTo("alert-ann@example.com")).hasSize(2);
        assertThat(discordPosts(path)).isEqualTo(2);
    }

    @Test
    void aDeletedDiscordWebhookFailsOnceAndIsNotRetried() {
        String path = "/api/webhooks/1002/bob-token";
        discord.stubFor(post(urlPathEqualTo(path)).willReturn(aResponse().withStatus(404)));
        Watch watch = watch("alert-bob@example.com", false, path, "1174180");
        double failedBefore = alerts("failed", "DISCORD");

        check(watch, "1174180", HALF_PRICE);

        await().atMost(WAIT).until(() -> notifications(watch).equals(List.of("DISCORD FAILED 1")));
        String error = jdbc.sql("SELECT last_error FROM notification WHERE watch_id = ?")
                .param(watch.getId()).query(String.class).single();
        assertThat(error).contains("404");
        assertThat(alerts("failed", "DISCORD")).isGreaterThan(failedBefore);
        assertThat(discordPosts(path)).isEqualTo(1);
    }

    @Test
    void aTemporaryFailureIsRetriedUntilItIsSent() {
        String path = "/api/webhooks/1003/cid-token";
        discord.stubFor(post(urlPathEqualTo(path)).inScenario("cid").whenScenarioStateIs(STARTED)
                .willReturn(aResponse().withStatus(503)).willSetStateTo("recovered"));
        discord.stubFor(post(urlPathEqualTo(path)).inScenario("cid").whenScenarioStateIs("recovered")
                .willReturn(aResponse().withStatus(204)));
        Watch watch = watch("alert-cid@example.com", false, path, "1145360");

        check(watch, "1145360", HALF_PRICE);

        await().atMost(WAIT).until(() -> notifications(watch).equals(List.of("DISCORD SENT 2")));
        assertThat(discordPosts(path)).isEqualTo(2);
    }
}
