package com.omiranimsath.lootdrop.check;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.serviceUnavailable;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.omiranimsath.lootdrop.account.AccountService;
import com.omiranimsath.lootdrop.queue.AwsProperties;
import com.omiranimsath.lootdrop.queue.SqsQueue;
import com.omiranimsath.lootdrop.store.GameDetails;
import com.omiranimsath.lootdrop.store.Price;
import com.omiranimsath.lootdrop.store.Store;
import com.omiranimsath.lootdrop.support.ElasticMqTestConfiguration;
import com.omiranimsath.lootdrop.support.PostgresTestConfiguration;
import com.omiranimsath.lootdrop.watch.Watch;
import com.omiranimsath.lootdrop.watch.WatchRules;
import com.omiranimsath.lootdrop.watch.WatchService;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Objects;
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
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
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.QueueAttributeName;

/**
 * The worker end to end: the scheduler claims due trackers and queues them on SQS (ElasticMQ),
 * the listener picks the message up, the worker asks "Steam" (WireMock) and records the result
 * in PostgreSQL. The scheduler's timer is pushed far out, so each test triggers it itself.
 */
// A mock web environment, like the real worker, which also runs as a web application (for health checks).
@SpringBootTest(webEnvironment = WebEnvironment.MOCK, properties = {
        "lootdrop.prices.schedule-initial-delay=1h",
        "lootdrop.aws.queues.retry-delay=0s",
        // This test is about checks; AlertFlowIntegrationTest covers sending the alerts they cause.
        "lootdrop.notifications.relay-initial-delay=1h"})
@ActiveProfiles("worker")
@Import({PostgresTestConfiguration.class, ElasticMqTestConfiguration.class})
@TestMethodOrder(OrderAnnotation.class)
class PriceCheckFlowIntegrationTest {

    private static final WatchRules ANY_DISCOUNT = new WatchRules(true, null, null, false, false);
    private static final Duration WAIT = Duration.ofSeconds(30);

    @RegisterExtension
    static final WireMockExtension steam = WireMockExtension.newInstance()
            .options(wireMockConfig().dynamicPort())
            .build();

    @DynamicPropertySource
    static void pointSteamAtWireMock(DynamicPropertyRegistry registry) {
        registry.add("lootdrop.steam.base-url", steam::baseUrl);
        registry.add("lootdrop.steam.rate-limit.period", () -> "1ms");
        registry.add("lootdrop.steam.retry.initial-backoff", () -> "10ms");
    }

    @Autowired
    private AccountService accounts;

    @Autowired
    private WatchService watches;

    @Autowired
    private PriceCheckScheduler scheduler;

    @Autowired
    @Qualifier("priceCheckQueue")
    private SqsQueue priceCheckQueue;

    @Autowired
    private SqsClient sqs;

    @Autowired
    private AwsProperties aws;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private MeterRegistry meters;

    private double count(String counter) {
        Counter found = meters.find(counter).counter();
        return found == null ? 0 : found.count();
    }

    private Watch watch(String email, String appId) {
        long userId = Objects.requireNonNull(accounts.register(email, "correct horse battery", "Tester").getId());
        GameDetails game = new GameDetails(Store.STEAM, appId, "Game " + appId, "game", null,
                "https://store.steampowered.com/app/" + appId + "/", false, false, null, new Price("USD", 5999, 5999, 0));
        return watches.create(userId, game, "LK", ANY_DISCOUNT);
    }

    private void makeDue(Watch watch) {
        jdbc.sql("UPDATE price_tracker SET next_check_at = now() - interval '1 minute' WHERE id = ?")
                .param(watch.getTracker().getId()).update();
    }

    private static void steamPrices(String appId, String priceOverview) {
        steam.stubFor(get(urlPathEqualTo("/api/appdetails"))
                .withQueryParam("appids", equalTo(appId))
                .withQueryParam("filters", equalTo("price_overview"))
                .willReturn(okJson("""
                        { "%s": { "success": true, "data": { "price_overview": %s } } }""".formatted(appId, priceOverview))));
    }

    private long snapshots(Watch watch) {
        return jdbc.sql("SELECT count(*) FROM price_snapshot s JOIN price_tracker t ON t.game_id = s.game_id"
                        + " AND t.country_code = s.country_code WHERE t.id = ?")
                .param(watch.getTracker().getId()).query(Long.class).single();
    }

    private <T> T tracker(Watch watch, String column, Class<T> type) {
        return jdbc.sql("SELECT " + column + " FROM price_tracker WHERE id = ?")
                .param(watch.getTracker().getId()).query(type).single();
    }

    @Test
    @Order(1)
    void aDueTrackerIsCheckedThroughTheQueueAndAPriceChangeIsRecorded() {
        Watch watch = watch("pc-ann@example.com", "1245620");
        double checksBefore = count("lootdrop.checks");
        makeDue(watch);
        steamPrices("1245620", """
                { "currency": "USD", "initial": 5999, "final": 2999, "discount_percent": 50, "final_formatted": "$29.99" }""");

        scheduler.queueDueChecks();

        await().atMost(WAIT).until(() -> snapshots(watch) == 2);
        assertThat(tracker(watch, "last_final_minor", Long.class)).isEqualTo(2999);
        assertThat(tracker(watch, "consecutive_failures", Integer.class)).isZero();
        // Counted for the CloudWatch metrics and alarms.
        await().atMost(WAIT).until(() -> count("lootdrop.checks") > checksBefore);
        assertThat(meters.get("lootdrop.steam.requests").timer().count()).isPositive();
        // ShedLock recorded the run in UTC clock time from the database, whatever the JVM's time zone.
        // (With timestamptz columns this was off by the zone's offset, 5.5 hours in Sri Lanka.)
        // Compared with the JVM's clock, not in SQL: a query would run in the same session time zone
        // and the error would cancel out. extract(epoch) reads a plain timestamp as UTC.
        double lockedAt = jdbc.sql("SELECT extract(epoch FROM locked_at) FROM shedlock WHERE name = 'price-check-scheduler'")
                .query(Double.class).single();
        assertThat(Math.abs(lockedAt - Instant.now().getEpochSecond())).isLessThan(120);
        // The next check is one interval (6h) after this one.
        assertThat(tracker(watch, "next_check_at", OffsetDateTime.class).toInstant())
                .isAfter(Instant.now().plus(Duration.ofHours(5)));
    }

    @Test
    @Order(2)
    void anUnchangedPriceAddsNoHistoryPoint() {
        Watch watch = watch("pc-bob@example.com", "1174180");
        makeDue(watch);
        steamPrices("1174180", """
                { "currency": "USD", "initial": 5999, "final": 5999, "discount_percent": 0, "final_formatted": "$59.99" }""");
        Instant before = tracker(watch, "last_checked_at", OffsetDateTime.class).toInstant();

        scheduler.queueDueChecks();

        await().atMost(WAIT).until(() -> tracker(watch, "last_checked_at", OffsetDateTime.class).toInstant().isAfter(before));
        assertThat(snapshots(watch)).isEqualTo(1);
    }

    @Test
    @Order(3)
    void aTrackerNobodyWatchesGoesIdleWithoutAskingTheStore() {
        Watch watch = watch("pc-cid@example.com", "1145350");
        jdbc.sql("DELETE FROM app_user WHERE email = 'pc-cid@example.com'").update(); // cascades to the watch
        makeDue(watch);

        scheduler.queueDueChecks();

        await().atMost(WAIT).until(() -> tracker(watch, "status", String.class).equals("IDLE"));
        steam.verify(0, getRequestedFor(urlPathEqualTo("/api/appdetails")).withQueryParam("appids", equalTo("1145350")));
    }

    @Test
    @Order(4)
    void aMessageThatKeepsFailingEndsUpInTheDeadLetterQueue() {
        priceCheckQueue.send("this is not a price check");

        String dlqUrl = sqs.getQueueUrl(request -> request.queueName(aws.queues().priceChecks() + "-dlq")).queueUrl();
        await().atMost(WAIT).until(() -> Integer.parseInt(sqs.getQueueAttributes(request -> request.queueUrl(dlqUrl)
                        .attributeNames(QueueAttributeName.APPROXIMATE_NUMBER_OF_MESSAGES))
                .attributes().get(QueueAttributeName.APPROXIMATE_NUMBER_OF_MESSAGES)) == 1);
    }

    @Test
    @Order(5) // last: the failed calls count towards the Steam circuit breaker
    void aStoreOutageSchedulesARetryWithAGrowingDelay() {
        Watch watch = watch("pc-dee@example.com", "570");
        double failuresBefore = count("lootdrop.check.failures");
        makeDue(watch);
        steam.stubFor(get(urlPathEqualTo("/api/appdetails")).withQueryParam("appids", equalTo("570"))
                .willReturn(serviceUnavailable()));

        scheduler.queueDueChecks();

        await().atMost(WAIT).until(() -> tracker(watch, "consecutive_failures", Integer.class) == 1);
        // The first retry waits first-retry-delay (15 min), not the full 6 hours.
        Instant next = tracker(watch, "next_check_at", OffsetDateTime.class).toInstant();
        assertThat(next).isBetween(Instant.now().plus(Duration.ofMinutes(14)), Instant.now().plus(Duration.ofMinutes(16)));
        assertThat(snapshots(watch)).isEqualTo(1);
        // The CloudWatch alarm for a high failure rate reads this.
        await().atMost(WAIT).until(() -> count("lootdrop.check.failures") > failuresBefore);
    }
}
