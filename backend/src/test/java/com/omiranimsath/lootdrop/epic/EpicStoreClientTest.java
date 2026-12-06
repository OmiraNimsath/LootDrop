package com.omiranimsath.lootdrop.epic;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.omiranimsath.lootdrop.store.GameStoreUnavailableException;
import com.omiranimsath.lootdrop.support.Fixtures;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

class EpicStoreClientTest {

    private static final String USER_AGENT = "LootDrop/0.1 (+https://github.com/lootdrop-org/LootDrop)";

    @RegisterExtension
    static final WireMockExtension epic = WireMockExtension.newInstance()
            .options(wireMockConfig().dynamicPort())
            .build();

    private EpicStoreClient client;

    @BeforeEach
    void setUp() {
        client = new EpicStoreClient(RestClient.builder(), new EpicProperties(epic.baseUrl(), "LK", "en-US",
                Duration.ofSeconds(2), Duration.ofSeconds(2), USER_AGENT, Duration.ofHours(3)),
                JsonMapper.builder().build());
    }

    @Test
    void asksForTheRegionWithAnHonestUserAgentAndReadsTheFeed() {
        epic.stubFor(get(urlPathEqualTo("/freeGamesPromotions"))
                .willReturn(okJson(Fixtures.read("epic/free-games-promotions-lk.json"))));

        EpicFeed feed = client.fetchFreeGames(Instant.parse("2026-12-06T15:30:00Z"));

        assertThat(feed.freeNow()).extracting(EpicPromotion::title).containsExactly("Strange Antiquities");
        epic.verify(getRequestedFor(urlPathEqualTo("/freeGamesPromotions"))
                .withQueryParam("locale", equalTo("en-US"))
                .withQueryParam("country", equalTo("LK"))
                .withQueryParam("allowCountries", equalTo("LK"))
                .withHeader("User-Agent", equalTo(USER_AGENT)));
    }

    @Test
    void aServerErrorIsWorthRetrying() {
        epic.stubFor(get(urlPathEqualTo("/freeGamesPromotions")).willReturn(aResponse().withStatus(503)));

        assertThatThrownBy(() -> client.fetchFreeGames(Instant.now()))
                .isInstanceOfSatisfying(GameStoreUnavailableException.class, e -> assertThat(e.isRetryable()).isTrue());
    }

    @Test
    void anUnreadableAnswerIsNot() {
        epic.stubFor(get(urlPathEqualTo("/freeGamesPromotions")).willReturn(okJson("{\"errors\": [\"oops\"]}")));

        assertThatThrownBy(() -> client.fetchFreeGames(Instant.now()))
                .isInstanceOfSatisfying(GameStoreUnavailableException.class, e -> assertThat(e.isRetryable()).isFalse());
    }
}
