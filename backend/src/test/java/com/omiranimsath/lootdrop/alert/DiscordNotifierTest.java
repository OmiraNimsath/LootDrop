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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.web.client.RestClient;

class DiscordNotifierTest {

    private static final String WEBHOOK = "https://discord.com/api/webhooks/123456/abc-DEF_789";
    private static final String PATH = "/api/webhooks/123456/abc-DEF_789";
    private static final AlertMessage MESSAGE = new AlertMessage("Hades is 50% off", "Now USD 12.49 (was USD 24.99).",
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
                // Mentions are switched off, so a game called "@everyone" can't ping a whole server.
                .withRequestBody(matchingJsonPath("$.allowed_mentions.parse.size()", equalTo("0"))));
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
