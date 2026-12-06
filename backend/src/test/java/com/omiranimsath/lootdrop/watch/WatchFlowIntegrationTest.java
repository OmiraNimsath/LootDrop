package com.omiranimsath.lootdrop.watch;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.omiranimsath.lootdrop.store.GameDetails;
import com.omiranimsath.lootdrop.store.Price;
import com.omiranimsath.lootdrop.store.Store;
import com.omiranimsath.lootdrop.support.BrowserSession;
import com.omiranimsath.lootdrop.support.Fixtures;
import com.omiranimsath.lootdrop.support.PostgresTestConfiguration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.client.EntityExchangeResult;
import org.springframework.test.web.servlet.client.RestTestClient;

/**
 * The watchlist end to end: real HTTP with cookies and CSRF, real PostgreSQL, and WireMock
 * standing in for Steam with recorded responses. The database is shared by the tests in this
 * class, so each test uses its own users and games.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
@Import(PostgresTestConfiguration.class)
class WatchFlowIntegrationTest {

    private static final String PASSWORD = "correct horse battery";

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
    private RestTestClient client;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private WatchService watches;

    @BeforeEach
    void steamKnowsThreeGames() {
        stubAppDetails("1245620", "steam/appdetails-1245620-paid.json");
        stubAppDetails("5532670", "steam/appdetails-5532670-coming-soon.json");
        stubAppDetails("1174180", "steam/appdetails-1174180-discounted.json");
    }

    private static void stubAppDetails(String appId, String fixture) {
        steam.stubFor(get(urlPathEqualTo("/api/appdetails"))
                .withQueryParam("appids", equalTo(appId))
                .willReturn(okJson(Fixtures.read(fixture))));
    }

    private static Map<String, Object> watch(long appId, Map<String, Object> rules) {
        return Map.of("game", Map.of("appId", appId), "rules", rules);
    }

    @Test
    void addListChangeAndRemoveAWatch() {
        BrowserSession wes = BrowserSession.signedIn(client, "wes@example.com", PASSWORD);

        EntityExchangeResult<Map> created = wes.postJson("/watches", watch(1245620, Map.of("anyDiscount", true)))
                .expectStatus().isCreated()
                .expectBody(Map.class).returnResult();
        long id = ((Number) created.getResponseBody().get("id")).longValue();
        assertThat(created.getResponseHeaders().getLocation()).hasPath("/api/watches/" + id);

        long gameId = ((Number) ((Map<?, ?>) created.getResponseBody().get("game")).get("id")).longValue();
        // Adding the watch recorded the first point of the game's price history.
        wes.get("/games/" + gameId + "/prices").expectStatus().isOk().expectBody()
                .jsonPath("$.points.length()").isEqualTo(1)
                .jsonPath("$.points[0].price.finalMinor").isEqualTo(5999)
                .jsonPath("$.lowest.price.finalMinor").isEqualTo(5999)
                .jsonPath("$.lastCheckedAt").isNotEmpty();

        wes.get("/watches").expectStatus().isOk().expectBody()
                .jsonPath("$.totalItems").isEqualTo(1)
                .jsonPath("$.items[0].id").isEqualTo(id)
                .jsonPath("$.items[0].game.name").isEqualTo("ELDEN RING")
                .jsonPath("$.items[0].countryCode").isEqualTo("LK")
                .jsonPath("$.items[0].price.currency").isEqualTo("USD")
                .jsonPath("$.items[0].price.finalMinor").isEqualTo(5999);

        wes.patchJson("/watches/" + id, Map.of("paused", true, "rules", Map.of("minDiscountPercent", 30)))
                .expectStatus().isOk();
        wes.get("/watches/" + id).expectStatus().isOk().expectBody()
                .jsonPath("$.paused").isEqualTo(true)
                .jsonPath("$.rules.anyDiscount").isEqualTo(false)
                .jsonPath("$.rules.minDiscountPercent").isEqualTo(30);

        // Someone else can't see it, change it or delete it, and can't tell that it exists.
        BrowserSession xia = BrowserSession.signedIn(client, "xia@example.com", PASSWORD);
        xia.get("/watches/" + id).expectStatus().isNotFound();
        xia.patchJson("/watches/" + id, Map.of("paused", false)).expectStatus().isNotFound();
        xia.deleteJson("/watches/" + id, Map.of()).expectStatus().isNotFound();
        xia.get("/watches").expectStatus().isOk().expectBody().jsonPath("$.totalItems").isEqualTo(0);

        wes.deleteJson("/watches/" + id, Map.of()).expectStatus().isNoContent();
        wes.get("/watches/" + id).expectStatus().isNotFound();
        assertThat(trackerStatus("1245620")).isEqualTo("IDLE");
    }

    @Test
    void aComingSoonGameCanBeWatchedForReleaseButHasNoPriceForATarget() {
        BrowserSession yan = BrowserSession.signedIn(client, "yan@example.com", PASSWORD);

        yan.postJson("/watches", watch(5532670, Map.of("targetPriceMinor", 1000)))
                .expectStatus().isEqualTo(422)
                .expectBody().jsonPath("$.code").isEqualTo("NO_PRICE_FOR_TARGET");

        yan.postJson("/watches", watch(5532670, Map.of("onRelease", true)))
                .expectStatus().isCreated()
                .expectBody()
                .jsonPath("$.game.comingSoon").isEqualTo(true)
                .jsonPath("$.price").isEmpty()
                .jsonPath("$.rules.onRelease").isEqualTo(true);
    }

    @Test
    void twoUsersAddingTheSameNewGameAtOnceShareOneGameAndOneTracker() throws Exception {
        BrowserSession zoe = BrowserSession.signedIn(client, "zoe@example.com", PASSWORD);
        BrowserSession abe = BrowserSession.signedIn(client, "abe@example.com", PASSWORD);
        CountDownLatch start = new CountDownLatch(1);

        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            List<Future<Integer>> results = List.of(zoe, abe).stream()
                    .map(browser -> pool.submit(() -> {
                        start.await();
                        return browser.postJson("/watches", watch(1174180, Map.of("anyDiscount", true)))
                                .returnResult().getStatus().value();
                    }))
                    .toList();
            start.countDown();

            for (Future<Integer> result : results) {
                assertThat(result.get()).isEqualTo(201);
            }
        }
        assertThat(count("SELECT count(*) FROM game WHERE store_game_id = '1174180'")).isEqualTo(1);
        assertThat(count("""
                SELECT count(*) FROM price_tracker t JOIN game g ON g.id = t.game_id
                WHERE g.store_game_id = '1174180'""")).isEqualTo(1);
        assertThat(count("""
                SELECT count(*) FROM price_snapshot s JOIN game g ON g.id = s.game_id
                WHERE g.store_game_id = '1174180'""")).isEqualTo(1);
        assertThat(count("""
                SELECT count(*) FROM watch w JOIN price_tracker t ON t.id = w.tracker_id JOIN game g ON g.id = t.game_id
                WHERE g.store_game_id = '1174180'""")).isEqualTo(2);
    }

    /**
     * The same race as above, made certain: two threads add the same brand-new game at the same
     * instant, ten times over. Without INSERT ... ON CONFLICT DO NOTHING for the game and the
     * tracker, one of each pair would fail on a unique constraint.
     */
    @Test
    void simultaneousFirstWatchesOfANewGameNeverFail() throws Exception {
        BrowserSession.signedIn(client, "cat@example.com", PASSWORD);
        BrowserSession.signedIn(client, "dan@example.com", PASSWORD);
        List<Long> users = List.of(userId("cat@example.com"), userId("dan@example.com"));
        WatchRules rules = new WatchRules(true, null, null, false, false);

        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            for (int round = 0; round < 10; round++) {
                GameDetails game = new GameDetails(Store.STEAM, "770" + round, "Race " + round, "game", null,
                        "https://store.steampowered.com/app/770" + round + "/", false, false, null,
                        new Price("USD", 1999, 999, 50));
                CyclicBarrier together = new CyclicBarrier(2);
                List<Future<Long>> trackers = users.stream()
                        .map(user -> pool.submit(() -> {
                            together.await();
                            return watches.create(user, game, "LK", rules).getTracker().getId();
                        }))
                        .toList();

                assertThat(trackers.get(0).get()).isEqualTo(trackers.get(1).get());
            }
        }
        assertThat(count("SELECT count(*) FROM game WHERE store_game_id LIKE '770_'")).isEqualTo(10);
        assertThat(count("""
                SELECT count(*) FROM price_snapshot s JOIN game g ON g.id = s.game_id
                WHERE g.store_game_id LIKE '770_'""")).isEqualTo(10);
    }

    @Test
    void deletingTheAccountDeletesItsWatches() {
        BrowserSession bea = BrowserSession.signedIn(client, "bea@example.com", PASSWORD);
        bea.postJson("/watches", watch(1245620, Map.of("freeToKeep", true))).expectStatus().isCreated();
        long userId = userId("bea@example.com");

        bea.deleteJson("/me", Map.of("password", PASSWORD)).expectStatus().isNoContent();

        assertThat(jdbc.sql("SELECT count(*) FROM watch WHERE user_id = ?").param(userId).query(Long.class).single())
                .isZero();
    }

    private String trackerStatus(String appId) {
        return jdbc.sql("""
                        SELECT t.status FROM price_tracker t JOIN game g ON g.id = t.game_id
                        WHERE g.store_game_id = ? AND t.country_code = 'LK'""")
                .param(appId).query(String.class).single();
    }

    private long userId(String email) {
        return jdbc.sql("SELECT id FROM app_user WHERE email = ?").param(email).query(Long.class).single();
    }

    private long count(String sql) {
        return jdbc.sql(sql).query(Long.class).single();
    }
}
