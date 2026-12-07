package com.omiranimsath.lootdrop.store.steam;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.anyRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.serverError;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.omiranimsath.lootdrop.store.GameDetails;
import com.omiranimsath.lootdrop.store.GameStoreUnavailableException;
import com.omiranimsath.lootdrop.store.Price;
import com.omiranimsath.lootdrop.store.PriceLookup;
import com.omiranimsath.lootdrop.store.SearchHit;
import com.omiranimsath.lootdrop.store.Store;
import com.omiranimsath.lootdrop.support.Fixtures;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.springframework.web.client.RestClient;

/**
 * Contract tests: WireMock plays Steam and replays responses recorded from the live API
 * (src/test/resources/fixtures/steam). If Steam changes its format, refresh the fixtures and
 * these tests show what broke.
 */
class SteamStoreClientTest {

    private static final String USER_AGENT = TestSteamProperties.USER_AGENT;

    @RegisterExtension
    static final WireMockExtension steam = WireMockExtension.newInstance()
            .options(wireMockConfig().dynamicPort())
            .build();

    private final SteamStoreClient client = client(50);

    private static SteamStoreClient client(int batchSize) {
        // No retries here, so each failure test sees exactly one request. SteamResilienceTest covers retries.
        var properties = TestSteamProperties.forUrl(steam.baseUrl()).batchSize(batchSize).build();
        return new SteamStoreClient(RestClient.builder(), properties, new SimpleMeterRegistry());
    }

    private static void stubAppDetails(String appId, String fixture) {
        steam.stubFor(get(urlPathEqualTo("/api/appdetails"))
                .withQueryParam("appids", equalTo(appId))
                .willReturn(okJson(Fixtures.read("steam/" + fixture))));
    }

    @Nested
    class FetchDetails {

        @Test
        void paidGame() {
            stubAppDetails("1245620", "appdetails-1245620-paid.json");

            GameDetails game = client.fetchDetails("1245620", "LK").orElseThrow();

            assertThat(game.store()).isEqualTo(Store.STEAM);
            assertThat(game.storeGameId()).isEqualTo("1245620");
            assertThat(game.name()).isEqualTo("ELDEN RING");
            assertThat(game.type()).isEqualTo("game");
            assertThat(game.storeUrl()).isEqualTo("https://store.steampowered.com/app/1245620/");
            assertThat(game.headerImageUrl()).startsWith("https://").contains("/1245620/header.jpg");
            assertThat(game.free()).isFalse();
            assertThat(game.comingSoon()).isFalse();
            assertThat(game.releaseDateText()).isEqualTo("24 Feb, 2022");
            assertThat(game.price()).isEqualTo(new Price("USD", 5999, 5999, 0));
        }

        @Test
        void discountedGame() {
            stubAppDetails("1174180", "appdetails-1174180-discounted.json");

            Price price = client.fetchDetails("1174180", "LK").orElseThrow().price();

            assertThat(price).isEqualTo(new Price("USD", 5999, 1499, 75));
            assertThat(price.isDiscounted()).isTrue();
        }

        @Test
        void freeGameHasNoPrice() {
            stubAppDetails("730", "appdetails-730-free.json");

            GameDetails game = client.fetchDetails("730", "LK").orElseThrow();

            assertThat(game.name()).isEqualTo("Counter-Strike 2");
            assertThat(game.free()).isTrue();
            assertThat(game.price()).isNull();
        }

        @Test
        void comingSoonGameHasReleaseDateButNoPrice() {
            stubAppDetails("5532670", "appdetails-5532670-coming-soon.json");

            GameDetails game = client.fetchDetails("5532670", "LK").orElseThrow();

            assertThat(game.comingSoon()).isTrue();
            assertThat(game.releaseDateText()).isEqualTo("6 Dec, 2026");
            assertThat(game.free()).isFalse();
            assertThat(game.price()).isNull();
        }

        @Test
        void unknownAppIsEmpty() {
            stubAppDetails("1", "appdetails-1-not-found.json");

            assertThat(client.fetchDetails("1", "LK")).isEmpty();
        }

        @Test
        void sendsCountryLanguageAndUserAgent() {
            stubAppDetails("1245620", "appdetails-1245620-paid.json");

            client.fetchDetails("1245620", "LK");

            steam.verify(getRequestedFor(urlPathEqualTo("/api/appdetails"))
                    .withQueryParam("appids", equalTo("1245620"))
                    .withQueryParam("cc", equalTo("lk"))
                    .withQueryParam("l", equalTo("english"))
                    .withHeader("User-Agent", equalTo(USER_AGENT)));
        }
    }

    @Nested
    class FetchPrices {

        @Test
        void mixedBatchCoversEveryOutcome() {
            steam.stubFor(get(urlPathEqualTo("/api/appdetails"))
                    .withQueryParam("filters", equalTo("price_overview"))
                    .willReturn(okJson(Fixtures.read("steam/prices-batch-mixed.json"))));

            Map<String, PriceLookup> prices = client.fetchPrices(
                    List.of("1245620", "1174180", "730", "1", "5532670", "1145350"), "LK");

            assertThat(prices).containsExactly(
                    Map.entry("1245620", new PriceLookup.Priced(new Price("USD", 5999, 5999, 0))),
                    Map.entry("1174180", new PriceLookup.Priced(new Price("USD", 5999, 1499, 75))),
                    Map.entry("730", new PriceLookup.Unpriced()),       // free: Steam sends "data": []
                    Map.entry("1", new PriceLookup.NotFound()),         // "success": false
                    Map.entry("5532670", new PriceLookup.Unpriced()),   // coming soon: "data": []
                    Map.entry("1145350", new PriceLookup.Priced(new Price("USD", 1049, 1049, 0))));

            steam.verify(1, getRequestedFor(urlPathEqualTo("/api/appdetails"))
                    .withQueryParam("appids", equalTo("1245620,1174180,730,1,5532670,1145350"))
                    .withQueryParam("cc", equalTo("lk")));
        }

        @Test
        void splitsIdsIntoBatches() {
            steam.stubFor(get(urlPathEqualTo("/api/appdetails")).willReturn(okJson("{}")));

            Map<String, PriceLookup> prices = client(2).fetchPrices(List.of("10", "20", "30", "40", "50"), "LK");

            assertThat(prices).hasSize(5).allSatisfy((id, lookup) -> assertThat(lookup).isEqualTo(new PriceLookup.NotFound()));
            steam.verify(3, getRequestedFor(urlPathEqualTo("/api/appdetails")));
            steam.verify(getRequestedFor(urlPathEqualTo("/api/appdetails")).withQueryParam("appids", equalTo("10,20")));
            steam.verify(getRequestedFor(urlPathEqualTo("/api/appdetails")).withQueryParam("appids", equalTo("30,40")));
            steam.verify(getRequestedFor(urlPathEqualTo("/api/appdetails")).withQueryParam("appids", equalTo("50")));
        }

        @Test
        void asksForEachAppOnlyOnce() {
            steam.stubFor(get(urlPathEqualTo("/api/appdetails")).willReturn(okJson("{}")));

            Map<String, PriceLookup> prices = client.fetchPrices(List.of("730", "730", "0730"), "LK");

            assertThat(prices).containsOnlyKeys("730");
            steam.verify(getRequestedFor(urlPathEqualTo("/api/appdetails")).withQueryParam("appids", equalTo("730")));
        }
    }

    @Nested
    class Search {

        @Test
        void parsesSearchResults() {
            steam.stubFor(get(urlPathEqualTo("/api/storesearch/"))
                    .withQueryParam("term", equalTo("hades"))
                    .withQueryParam("cc", equalTo("lk"))
                    .willReturn(okJson(Fixtures.read("steam/storesearch-hades.json"))));

            List<SearchHit> hits = client.search("  hades ", "LK");

            assertThat(hits).isNotEmpty();
            assertThat(hits.getFirst()).satisfies(hit -> {
                assertThat(hit.storeGameId()).isEqualTo("1145350");
                assertThat(hit.name()).isEqualTo("Hades II");
                assertThat(hit.imageUrl()).startsWith("https://");
                assertThat(hit.price()).isEqualTo(new Price("USD", 1049, 1049, 0));
            });
        }

        @Test
        void blankQueryDoesNotCallSteam() {
            assertThat(client.search("   ", "LK")).isEmpty();
            steam.verify(0, anyRequestedFor(anyUrl()));
        }
    }

    @Nested
    class Failures {

        @Test
        void serverErrorIsRetryable() {
            steam.stubFor(get(anyUrl()).willReturn(serverError()));

            assertThatThrownBy(() -> client.fetchDetails("730", "LK"))
                    .isInstanceOfSatisfying(GameStoreUnavailableException.class,
                            e -> assertThat(e.isRetryable()).isTrue());
        }

        @Test
        void tooManyRequestsIsRetryable() {
            steam.stubFor(get(anyUrl()).willReturn(aResponse().withStatus(429)));

            assertThatThrownBy(() -> client.fetchDetails("730", "LK"))
                    .isInstanceOfSatisfying(GameStoreUnavailableException.class,
                            e -> assertThat(e.isRetryable()).isTrue());
        }

        @Test
        void clientErrorIsNotRetryable() {
            steam.stubFor(get(anyUrl()).willReturn(aResponse().withStatus(404)));

            assertThatThrownBy(() -> client.fetchDetails("730", "LK"))
                    .isInstanceOfSatisfying(GameStoreUnavailableException.class,
                            e -> assertThat(e.isRetryable()).isFalse());
        }

        @Test
        void unreadableJsonIsNotRetryable() {
            steam.stubFor(get(anyUrl()).willReturn(okJson("{ not json")));

            assertThatThrownBy(() -> client.fetchDetails("730", "LK"))
                    .isInstanceOfSatisfying(GameStoreUnavailableException.class,
                            e -> assertThat(e.isRetryable()).isFalse());
        }

        @Test
        void slowResponseTimesOutAndIsRetryable() {
            steam.stubFor(get(anyUrl()).willReturn(okJson("{}").withFixedDelay(2_000)));

            assertThatThrownBy(() -> client.fetchDetails("730", "LK"))
                    .isInstanceOfSatisfying(GameStoreUnavailableException.class,
                            e -> assertThat(e.isRetryable()).isTrue());
        }

        @Test
        void doesNotFollowRedirects() {
            steam.stubFor(get(urlPathEqualTo("/api/appdetails"))
                    .willReturn(aResponse().withStatus(302).withHeader("Location", steam.baseUrl() + "/elsewhere")));

            assertThatThrownBy(() -> client.fetchDetails("730", "LK"))
                    .isInstanceOf(GameStoreUnavailableException.class);
            steam.verify(0, getRequestedFor(urlPathEqualTo("/elsewhere")));
        }

        @Test
        void rejectsNonNumericIdsBeforeAnyRequest() {
            List<String> idsWithBadOne = List.of("730", "x");

            assertThatThrownBy(() -> client.fetchDetails("../../admin", "LK"))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> client.fetchPrices(idsWithBadOne, "LK"))
                    .isInstanceOf(IllegalArgumentException.class);
            steam.verify(0, anyRequestedFor(anyUrl()));
        }

        @Test
        void rejectsInvalidCountryCode() {
            assertThatThrownBy(() -> client.fetchDetails("730", "LKA"))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }
}
