package com.omiranimsath.lootdrop.store.steam;

import com.omiranimsath.lootdrop.store.GameDetails;
import com.omiranimsath.lootdrop.store.GameStoreClient;
import com.omiranimsath.lootdrop.store.GameStoreUnavailableException;
import com.omiranimsath.lootdrop.store.PriceLookup;
import com.omiranimsath.lootdrop.store.SearchHit;
import com.omiranimsath.lootdrop.store.Store;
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
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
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
 *   <li>An honest User-Agent, and batched price requests.</li>
 * </ul>
 */
@Component
public class SteamStoreClient implements GameStoreClient {

    private static final String APP_DETAILS_PATH = "/api/appdetails";
    private static final String STORE_SEARCH_PATH = "/api/storesearch/";

    private final RestClient http;
    private final int priceBatchSize;

    public SteamStoreClient(RestClient.Builder restClientBuilder, SteamProperties properties) {
        HttpClientSettings settings = HttpClientSettings.defaults()
                .withTimeouts(properties.connectTimeout(), properties.readTimeout())
                .withRedirects(HttpRedirects.DONT_FOLLOW);

        this.http = restClientBuilder
                .baseUrl(properties.baseUrl())
                .defaultHeader(HttpHeaders.USER_AGENT, properties.userAgent())
                .requestFactory(ClientHttpRequestFactoryBuilder.jdk().build(settings))
                .build();
        this.priceBatchSize = properties.priceBatchSize();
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

    private JsonNode getJson(Function<UriBuilder, URI> uri) {
        JsonNode body;
        try {
            body = http.get().uri(uri).retrieve().body(JsonNode.class);
        } catch (RestClientException e) {
            // Covers network errors, timeouts, 4xx/5xx statuses and unreadable JSON.
            throw new GameStoreUnavailableException("Steam request failed: " + e.getMessage(), e);
        }
        if (body == null || !body.isObject()) {
            // For example a redirect we did not follow, or a literal "null" body.
            throw new GameStoreUnavailableException("Steam returned no usable JSON object");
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
