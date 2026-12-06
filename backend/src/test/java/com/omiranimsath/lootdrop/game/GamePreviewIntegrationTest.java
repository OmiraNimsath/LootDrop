package com.omiranimsath.lootdrop.game;

import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.serviceUnavailable;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.omiranimsath.lootdrop.support.BrowserSession;
import com.omiranimsath.lootdrop.support.Fixtures;
import com.omiranimsath.lootdrop.support.PostgresTestConfiguration;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.client.RestTestClient;

/**
 * The whole application, end to end, with WireMock standing in for Steam. This is milestone M1's
 * check that "pasting a Steam link shows the correct LK price", using recorded responses.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
@Import(PostgresTestConfiguration.class)
class GamePreviewIntegrationTest {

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

    @Test
    void pastingASteamLinkShowsTheSriLankaPrice() {
        steam.stubFor(get(urlPathEqualTo("/api/appdetails"))
                .withQueryParam("appids", equalTo("1174180"))
                .withQueryParam("cc", equalTo("lk"))
                .willReturn(okJson(Fixtures.read("steam/appdetails-1174180-discounted.json"))));

        // Signed out, like a visitor on the landing page. The browser still needs its CSRF token for a POST.
        BrowserSession.open(client)
                .postJson("/games/resolve", Map.of("url", "https://store.steampowered.com/app/1174180/Red_Dead_Redemption_2/"))
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.name").isEqualTo("Red Dead Redemption 2")
                .jsonPath("$.country").isEqualTo("LK")
                .jsonPath("$.price.currency").isEqualTo("USD")
                .jsonPath("$.price.initialMinor").isEqualTo(5999)
                .jsonPath("$.price.finalMinor").isEqualTo(1499)
                .jsonPath("$.price.discountPercent").isEqualTo(75);
    }

    @Test
    void searchReturnsSteamResults() {
        steam.stubFor(get(urlPathEqualTo("/api/storesearch/"))
                .willReturn(okJson(Fixtures.read("steam/storesearch-hades.json"))));

        client.get().uri("/games/search?q=hades")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.items[0].name").isEqualTo("Hades II")
                .jsonPath("$.items[0].price.finalMinor").isEqualTo(1049);
    }

    @Test
    void steamOutageBecomes503ProblemDetails() {
        steam.stubFor(get(anyUrl()).willReturn(serviceUnavailable()));

        BrowserSession.open(client)
                .postJson("/games/resolve", Map.of("appId", 4242))
                .expectStatus().isEqualTo(503)
                .expectHeader().contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .expectHeader().valueEquals("Retry-After", "30")
                .expectBody().jsonPath("$.code").isEqualTo("STORE_UNAVAILABLE");
    }
}
