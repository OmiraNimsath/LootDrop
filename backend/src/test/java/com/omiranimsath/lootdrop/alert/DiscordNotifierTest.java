package com.omiranimsath.lootdrop.alert;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.anyRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.github.tomakehurst.wiremock.http.Fault;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.web.client.RestClient;

class DiscordNotifierTest {

    private static final String WEBHOOK = "https://discord.com/api/webhooks/123456/abc-DEF_789";
    private static final String PATH = "/api/webhooks/123456/abc-DEF_789";
    private static final AlertMessage MESSAGE = new AlertMessage("Hades is 50% off", "Now USD 12.49 (was USD 24.99).",
            List.of(new AlertMessage.Detail("Was", "USD 24.99"), new AlertMessage.Detail("Now", "USD 12.49"),
                    new AlertMessage.Detail("Discount", "50% off"), new AlertMessage.Detail("Lowest tracked", "USD 9.99")),
            "https://lootdrop.example/games/42", "https://store.steampowered.com/app/1145360/", "https://cdn.example/h.jpg");

    @RegisterExtension
    static final WireMockExtension discord = WireMockExtension.newInstance()
            .options(wireMockConfig().dynamicPort())
            .build();

    private DiscordNotifier notifier;

    @BeforeEach
    void setUp() {
        notifier = new DiscordNotifier(RestClient.builder(), new NotificationProperties(5, 100, Duration.ofMinutes(30),
                URI.create("https://lootdrop.example"), URI.create(discord.baseUrl()), Duration.ofMinutes(1),
                new NotificationProperties.Mail("smtp", "alerts@lootdrop.example")));
    }

    @Test
    void postsAnEmbedToTheWebhookPathOnTheConfiguredHost() {
        discord.stubFor(post(urlPathEqualTo(PATH)).willReturn(aResponse().withStatus(204)));

        notifier.send(WEBHOOK, MESSAGE);

        discord.verify(postRequestedFor(urlPathEqualTo(PATH))
                .withHeader("Content-Type", equalTo("application/json"))
                .withRequestBody(matchingJsonPath("$.embeds[0].title", equalTo("Hades is 50% off")))
                .withRequestBody(matchingJsonPath("$.embeds[0].url", equalTo("https://lootdrop.example/games/42")))
                .withRequestBody(matchingJsonPath("$.embeds[0].thumbnail.url", equalTo("https://cdn.example/h.jpg")))
                // LootDrop violet (#a78bfa) and footer.
                .withRequestBody(matchingJsonPath("$.embeds[0].color", equalTo("10980346")))
                .withRequestBody(matchingJsonPath("$.embeds[0].footer.text", equalTo("LootDrop")))
                .withRequestBody(matchingJsonPath("$.embeds[0].fields.size()", equalTo("4")))
                .withRequestBody(matchingJsonPath("$.embeds[0].fields[0].name", equalTo("Was")))
                .withRequestBody(matchingJsonPath("$.embeds[0].fields[3].name", equalTo("Lowest tracked")))
                .withRequestBody(matchingJsonPath("$.embeds[0].fields[3].value", equalTo("USD 9.99")))
                // The prices are in the fields, so the description only holds the links.
                .withRequestBody(matchingJsonPath("$.embeds[0].description", equalTo(
                        "[View in LootDrop](https://lootdrop.example/games/42) · "
                                + "[Open the store page](https://store.steampowered.com/app/1145360/)")))
                // Mentions are switched off, so a game called "@everyone" can't ping a whole server.
                .withRequestBody(matchingJsonPath("$.allowed_mentions.parse.size()", equalTo("0"))));
    }

    @Test
    void anAlertWithoutDetailsKeepsItsSentenceAndAnEpicAlertLinksOnlyToTheStore() {
        AlertMessage test = new AlertMessage("Test alert from LootDrop", "Your alerts work.", List.of(),
                "https://lootdrop.example/watchlist", null, null);
        assertThat(DiscordNotifier.body(test).toString())
                .contains("description=Your alerts work.\n\n[View in LootDrop](https://lootdrop.example/watchlist)")
                .doesNotContain("fields=");

        String store = "https://store.epicgames.com/en-US/p/strange-antiquities-e37660";
        AlertMessage epic = new AlertMessage("Strange Antiquities is free on Epic Games", "Now free.",
                List.of(new AlertMessage.Detail("Now", "Free")), store, store, null);
        assertThat(DiscordNotifier.body(epic).toString())
                .contains("description=[Open the store page](" + store + ")")
                .doesNotContain("View in LootDrop");
    }

    @Test
    void longNamesAreShortenedToDiscordsLimits() {
        AlertMessage message = new AlertMessage("x".repeat(300), "", List.of(), null, null, null);

        @SuppressWarnings("unchecked")
        var embed = ((List<Map<String, Object>>) DiscordNotifier.body(message).get("embeds")).getFirst();
        assertThat((String) embed.get("title")).hasSize(256).endsWith("…");
        assertThat(embed).doesNotContainKey("description");
    }

    @Test
    void refusesAnythingButADiscordWebhookWithoutSendingIt() {
        assertThatThrownBy(() -> notifier.send("https://evil.example/api/webhooks/1/x", MESSAGE))
                .isInstanceOfSatisfying(DeliveryException.class, e -> assertThat(e.isPermanent()).isTrue());
        assertThatThrownBy(() -> notifier.send("https://discord.com.evil.example/api/webhooks/1/x", MESSAGE))
                .isInstanceOf(DeliveryException.class);
        discord.verify(0, anyRequestedFor(anyUrl()));
    }

    @Test
    void aDeletedWebhookIsAPermanentFailure() {
        discord.stubFor(post(urlPathEqualTo(PATH)).willReturn(aResponse().withStatus(404)));

        assertThatThrownBy(() -> notifier.send(WEBHOOK, MESSAGE))
                .isInstanceOfSatisfying(DeliveryException.class, e -> assertThat(e.isPermanent()).isTrue());
    }

    @Test
    void aNetworkErrorIsWorthRetryingAndTheErrorDoesNotRevealTheWebhookToken() {
        discord.stubFor(post(urlPathEqualTo(PATH)).willReturn(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER)));

        assertThatThrownBy(() -> notifier.send(WEBHOOK, MESSAGE))
                .isInstanceOfSatisfying(DeliveryException.class, e -> {
                    assertThat(e.isPermanent()).isFalse();
                    // The message is stored in the notification row and logged.
                    assertThat(e.getMessage()).startsWith("Discord could not be reached").doesNotContain("abc-DEF_789");
                });
    }

    @Test
    void rateLimitsAndDiscordErrorsAreWorthRetrying() {
        discord.stubFor(post(urlPathEqualTo(PATH)).willReturn(aResponse().withStatus(429)));
        assertThatThrownBy(() -> notifier.send(WEBHOOK, MESSAGE))
                .isInstanceOfSatisfying(DeliveryException.class, e -> assertThat(e.isPermanent()).isFalse());

        discord.stubFor(post(urlPathEqualTo(PATH)).willReturn(aResponse().withStatus(502)));
        assertThatThrownBy(() -> notifier.send(WEBHOOK, MESSAGE))
                .isInstanceOfSatisfying(DeliveryException.class, e -> assertThat(e.isPermanent()).isFalse());
    }
}
