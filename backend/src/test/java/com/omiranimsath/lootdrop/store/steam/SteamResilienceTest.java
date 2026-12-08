package com.omiranimsath.lootdrop.store.steam;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.serverError;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static com.github.tomakehurst.wiremock.stubbing.Scenario.STARTED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import com.github.tomakehurst.wiremock.http.Fault;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.omiranimsath.lootdrop.store.GameStoreUnavailableException;
import com.omiranimsath.lootdrop.support.Fixtures;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.springframework.web.client.RestClient;

/**
 * Tests the rate limiter, retry and circuit breaker around Steam calls ({@link SteamCallGuard}).
 * WireMock "scenarios" let a stub fail first and then succeed.
 */
class SteamResilienceTest {

    @RegisterExtension
    static final WireMockExtension steam = WireMockExtension.newInstance()
            .options(wireMockConfig().dynamicPort())
            .build();

    private static final String ELDEN_RING = Fixtures.read("steam/appdetails-1245620-paid.json");

    private static SteamStoreClient client(TestSteamProperties settings) {
        return new SteamStoreClient(RestClient.builder(), settings.build(), new SimpleMeterRegistry());
    }

    /** The first request gets {@code firstResponse}; every later one gets the real fixture. */
    private static void failOnceThenSucceed(ResponseDefinitionBuilder firstResponse) {
        steam.stubFor(get(anyUrl()).inScenario("flaky").whenScenarioStateIs(STARTED)
                .willReturn(firstResponse).willSetStateTo("recovered"));
        steam.stubFor(get(anyUrl()).inScenario("flaky").whenScenarioStateIs("recovered")
                .willReturn(okJson(ELDEN_RING)));
    }

    @Test
    void retriesAfterServerError() {
        failOnceThenSucceed(serverError());
        SteamStoreClient client = client(TestSteamProperties.forUrl(steam.baseUrl()).retries(3));

        assertThat(client.fetchDetails("1245620", "LK")).isPresent();
        steam.verify(2, getRequestedFor(anyUrl()));
    }

    @Test
    void retriesAfterTooManyRequests() {
        failOnceThenSucceed(aResponse().withStatus(429));
        SteamStoreClient client = client(TestSteamProperties.forUrl(steam.baseUrl()).retries(3));

        assertThat(client.fetchDetails("1245620", "LK")).isPresent();
        steam.verify(2, getRequestedFor(anyUrl()));
    }

    @Test
    void retriesAfterConnectionReset() {
        failOnceThenSucceed(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER));
        SteamStoreClient client = client(TestSteamProperties.forUrl(steam.baseUrl()).retries(3));

        assertThat(client.fetchDetails("1245620", "LK")).isPresent();
        steam.verify(2, getRequestedFor(anyUrl()));
    }

    @Test
    void givesUpAfterMaxAttempts() {
        steam.stubFor(get(anyUrl()).willReturn(serverError()));
        SteamStoreClient client = client(TestSteamProperties.forUrl(steam.baseUrl()).retries(3));

        assertThatThrownBy(() -> client.fetchDetails("1245620", "LK"))
                .isInstanceOf(GameStoreUnavailableException.class);
        steam.verify(3, getRequestedFor(anyUrl()));
    }

    @Test
    void doesNotRetryClientErrors() {
        steam.stubFor(get(anyUrl()).willReturn(aResponse().withStatus(404)));
        SteamStoreClient client = client(TestSteamProperties.forUrl(steam.baseUrl()).retries(3));

        assertThatThrownBy(() -> client.fetchDetails("1245620", "LK"))
                .isInstanceOf(GameStoreUnavailableException.class);
        steam.verify(1, getRequestedFor(anyUrl()));
    }

    @Test
    void doesNotRetryUnreadableResponses() {
        steam.stubFor(get(anyUrl()).willReturn(okJson("{ not json")));
        SteamStoreClient client = client(TestSteamProperties.forUrl(steam.baseUrl()).retries(3));

        assertThatThrownBy(() -> client.fetchDetails("1245620", "LK"))
                .isInstanceOf(GameStoreUnavailableException.class);
        steam.verify(1, getRequestedFor(anyUrl()));
    }

    @Test
    void circuitOpensAfterRepeatedFailuresAndThenFailsFast() {
        steam.stubFor(get(anyUrl()).willReturn(serverError()));
        SteamStoreClient client = client(TestSteamProperties.forUrl(steam.baseUrl())); // one attempt per call

        // The breaker judges after at least 5 calls; all 5 fail, which is over the 50% threshold.
        for (int call = 0; call < 5; call++) {
            assertThatThrownBy(() -> client.fetchDetails("1245620", "LK"))
                    .isInstanceOf(GameStoreUnavailableException.class);
        }
        steam.verify(5, getRequestedFor(anyUrl()));

        // The circuit is open: the next call fails at once, without touching Steam.
        assertThatThrownBy(() -> client.fetchDetails("1245620", "LK"))
                .isInstanceOfSatisfying(GameStoreUnavailableException.class, e -> {
                    assertThat(e.getMessage()).contains("circuit breaker");
                    assertThat(e.isRetryable()).isFalse();
                });
        steam.verify(5, getRequestedFor(anyUrl()));
    }

    @Test
    void openCircuitAlsoStopsRetriesInProgress() {
        steam.stubFor(get(anyUrl()).willReturn(serverError()));
        SteamStoreClient client = client(TestSteamProperties.forUrl(steam.baseUrl()).retries(3));

        // Call 1: attempts 1-3 fail. Call 2: attempts 4-5 fail, the circuit opens after the 5th,
        // and the 6th attempt is refused by the breaker, which the retry does not retry.
        for (int call = 0; call < 2; call++) {
            assertThatThrownBy(() -> client.fetchDetails("1245620", "LK"))
                    .isInstanceOf(GameStoreUnavailableException.class);
        }
        steam.verify(5, getRequestedFor(anyUrl()));
    }

    @Test
    void rateLimiterSpacesOutRequests() {
        steam.stubFor(get(anyUrl()).willReturn(okJson(ELDEN_RING)));
        SteamStoreClient client = client(TestSteamProperties.forUrl(steam.baseUrl())
                .rateLimit(Duration.ofMillis(300), Duration.ofSeconds(5)));

        long start = System.nanoTime();
        for (int call = 0; call < 3; call++) {
            client.fetchDetails("1245620", "LK");
        }
        Duration elapsed = Duration.ofNanos(System.nanoTime() - start);

        // One request per 300 ms period: the 2nd and 3rd calls each wait for a new period.
        assertThat(elapsed).isGreaterThanOrEqualTo(Duration.ofMillis(500));
        steam.verify(3, getRequestedFor(anyUrl()));
    }

    @Test
    void rateLimiterGivesUpWhenTheWaitIsTooLong() {
        steam.stubFor(get(anyUrl()).willReturn(okJson(ELDEN_RING)));
        SteamStoreClient client = client(TestSteamProperties.forUrl(steam.baseUrl())
                .rateLimit(Duration.ofSeconds(10), Duration.ofMillis(100)));

        assertThat(client.fetchDetails("1245620", "LK")).isPresent();
        assertThatThrownBy(() -> client.fetchDetails("1245620", "LK"))
                .isInstanceOfSatisfying(GameStoreUnavailableException.class,
                        e -> assertThat(e.getMessage()).contains("rate limit"));
        steam.verify(1, getRequestedFor(anyUrl()));
    }
}
