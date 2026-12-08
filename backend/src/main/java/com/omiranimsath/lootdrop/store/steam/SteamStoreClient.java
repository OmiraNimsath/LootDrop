package com.omiranimsath.lootdrop.store.steam;

import com.omiranimsath.lootdrop.store.GameDetails;
import com.omiranimsath.lootdrop.store.GameStoreClient;
import com.omiranimsath.lootdrop.store.GameStoreUnavailableException;
import com.omiranimsath.lootdrop.store.PriceLookup;
import com.omiranimsath.lootdrop.store.SearchHit;
import com.omiranimsath.lootdrop.store.Store;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.net.URI;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.function.Function;
import java.util.stream.Gatherers;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.boot.http.client.HttpRedirects;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriBuilder;
import tools.jackson.databind.JsonNode;

/**
 * Reads game details, prices and search results from the Steam store's unofficial JSON API.
 *
 * <p>Safety and politeness:
 * <ul>
 *   <li>Only ever calls {@code lootdrop.steam.base-url}. User input is reduced to a numeric
 *       app ID first, and redirects are not followed, so a request can never be steered to
 *       another host (server-side request forgery protection).</li>
 *   <li>Connect and read timeouts, so a slow Steam cannot tie up our threads.</li>
 *   <li>A rate limit, retries with back-off, and a circuit breaker ({@link SteamCallGuard}).</li>
 *   <li>An honest User-Agent, and batched price requests.</li>
 * </ul>
 */
@Component
public class SteamStoreClient implements GameStoreClient {

    private static final String APP_DETAILS_PATH = "/api/appdetails";
    private static final String STORE_SEARCH_PATH = "/api/storesearch/";

    private final RestClient http;
    private final SteamCallGuard guard;
    private final int priceBatchSize;
    private final Timer requests;

    public SteamStoreClient(RestClient.Builder restClientBuilder, SteamProperties properties, MeterRegistry meters) {
        HttpClientSettings settings = HttpClientSettings.defaults()
                .withTimeouts(properties.connectTimeout(), properties.readTimeout())
                .withRedirects(HttpRedirects.DONT_FOLLOW);

        this.http = restClientBuilder
                .baseUrl(properties.baseUrl())
                .defaultHeader(HttpHeaders.USER_AGENT, properties.userAgent())
                .requestFactory(ClientHttpRequestFactoryBuilder.jdk().build(settings))
                .build();
        this.guard = new SteamCallGuard(properties);
        this.priceBatchSize = properties.priceBatchSize();
        this.requests = Timer.builder("lootdrop.steam.requests")
                .description("How long Steam took to answer one request, retries counted separately")
                .register(meters);
    }

    @Override
    public Store store() {
        return Store.STEAM;
    }

    @Override
    public Optional<String> resolveGameId(String linkOrId) {
        OptionalLong appId = SteamLinkParser.parseAppId(linkOrId);
        return appId.isPresent() ? Optional.of(Long.toString(appId.getAsLong())) : Optional.empty();
    }

    @Override
    public Optional<GameDetails> fetchDetails(String gameId, String countryCode) {
        String appId = requireAppId(gameId);
        JsonNode body = getJson(uri -> uri.path(APP_DETAILS_PATH)
                .queryParam("appids", appId)
                .queryParam("cc", steamCountry(countryCode))
                .queryParam("l", "english")
                .build());
        return SteamJson.parseAppDetails(body, appId);
    }

    @Override
    public Map<String, PriceLookup> fetchPrices(Collection<String> gameIds, String countryCode) {
        List<String> appIds = gameIds.stream().map(SteamStoreClient::requireAppId).distinct().toList();
        String country = steamCountry(countryCode);

        // Steam returns several apps in one call only with filters=price_overview.
        // windowFixed splits the IDs into groups of at most priceBatchSize.
        Map<String, PriceLookup> results = new LinkedHashMap<>();
        for (List<String> batch : appIds.stream().gather(Gatherers.windowFixed(priceBatchSize)).toList()) {
            JsonNode body = getJson(uri -> uri.path(APP_DETAILS_PATH)
                    .queryParam("appids", String.join(",", batch))
                    .queryParam("cc", country)
                    .queryParam("filters", "price_overview")
                    .build());
            for (String appId : batch) {
                results.put(appId, SteamJson.parsePriceLookup(body.path(appId)));
            }
        }
        return results;
    }

    @Override
    public List<SearchHit> search(String query, String countryCode) {
        if (query == null || query.isBlank()) {
            return List.of();
        }
        JsonNode body = getJson(uri -> uri.path(STORE_SEARCH_PATH)
                .queryParam("term", query.strip())
                .queryParam("cc", steamCountry(countryCode))
                .queryParam("l", "english")
                .build());
        return SteamJson.parseSearch(body);
    }

    /** Sends one GET through the rate limiter, circuit breaker and retry (see {@link SteamCallGuard}). */
    private JsonNode getJson(Function<UriBuilder, URI> uri) {
        // Timed inside the guard: the time Steam took, not the time spent waiting for the rate limiter.
        return guard.call(() -> requests.record(() -> sendGet(uri)));
    }

    /** One HTTP attempt. Failures say whether a retry could help. */
    private JsonNode sendGet(Function<UriBuilder, URI> uri) {
        JsonNode body;
        try {
            body = http.get().uri(uri).retrieve().body(JsonNode.class);
        } catch (RestClientResponseException e) {
            // Steam answered with an error status. Only 429 (slow down) and 5xx may pass with time.
            HttpStatusCode status = e.getStatusCode();
            boolean retryable = status.value() == 429 || status.is5xxServerError();
            throw new GameStoreUnavailableException("Steam answered HTTP " + status.value(), e, retryable);
        } catch (ResourceAccessException e) {
            // No answer at all: connection refused, reset, or timed out.
            throw new GameStoreUnavailableException("Could not reach Steam: " + e.getMessage(), e, true);
        } catch (RestClientException e) {
            // An answer we could not read, such as broken JSON. Asking again won't fix it.
            throw new GameStoreUnavailableException("Unreadable response from Steam: " + e.getMessage(), e, false);
        }
        if (body == null || !body.isObject()) {
            // For example a redirect we did not follow, or a literal "null" body.
            throw new GameStoreUnavailableException("Steam returned no usable JSON object", null, false);
        }
        return body;
    }

    /** Normalises an app ID ("0730" becomes "730") and rejects anything that is not one. */
    private static String requireAppId(String gameId) {
        OptionalLong appId = SteamLinkParser.parseAppId(gameId);
        if (appId.isEmpty()) {
            throw new IllegalArgumentException("Not a Steam app ID: " + gameId);
        }
        return Long.toString(appId.getAsLong());
    }

    /** Steam's "cc" parameter is a lower-case ISO 3166 country code, for example "lk". */
    private static String steamCountry(String countryCode) {
        if (countryCode == null || !countryCode.matches("[A-Za-z]{2}")) {
            throw new IllegalArgumentException("Not a two-letter country code: " + countryCode);
        }
        return countryCode.toLowerCase(Locale.ROOT);
    }
}
