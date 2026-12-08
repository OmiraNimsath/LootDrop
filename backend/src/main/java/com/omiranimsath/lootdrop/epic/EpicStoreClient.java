package com.omiranimsath.lootdrop.epic;

import com.omiranimsath.lootdrop.store.GameStoreUnavailableException;
import java.net.http.HttpClient;
import java.time.Instant;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.boot.http.client.HttpRedirects;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Reads Epic's public free games feed: one plain GET with an honest User-Agent, every few hours.
 * Epic has no public price API for other games, and LootDrop doesn't try to get around that.
 */
@Component
public class EpicStoreClient {

    private final RestClient http;
    private final EpicProperties properties;
    private final JsonMapper json;

    public EpicStoreClient(RestClient.Builder builder, EpicProperties properties, JsonMapper json) {
        HttpClientSettings settings = HttpClientSettings.defaults()
                .withTimeouts(properties.connectTimeout(), properties.readTimeout())
                .withRedirects(HttpRedirects.DONT_FOLLOW);
        this.http = builder
                .baseUrl(properties.baseUrl())
                .defaultHeader(HttpHeaders.USER_AGENT, properties.userAgent())
                .requestFactory(ClientHttpRequestFactoryBuilder.jdk()
                        .withHttpClientCustomizer(client -> client.version(HttpClient.Version.HTTP_1_1))
                        .build(settings))
                .build();
        this.properties = properties;
        this.json = json;
    }

    /** @throws GameStoreUnavailableException if Epic didn't answer, or answered something unreadable */
    public EpicFeed fetchFreeGames(Instant now) {
        String body;
        try {
            body = http.get()
                    .uri(uri -> uri.path("/freeGamesPromotions")
                            .queryParam("locale", properties.locale())
                            .queryParam("country", properties.country())
                            .queryParam("allowCountries", properties.country())
                            .build())
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .body(String.class);
        } catch (RestClientResponseException e) {
            boolean retryable = e.getStatusCode().value() == 429 || e.getStatusCode().is5xxServerError();
            throw new GameStoreUnavailableException("Epic answered " + e.getStatusCode().value(), e, retryable);
        } catch (RestClientException e) {
            throw new GameStoreUnavailableException("Epic could not be reached", e, true);
        }
        try {
            return EpicFeedParser.parse(json.readTree(body == null ? "" : body), now);
        } catch (JacksonException | IllegalArgumentException e) {
            throw new GameStoreUnavailableException("Epic's free games feed could not be read", e, false);
        }
    }
}
