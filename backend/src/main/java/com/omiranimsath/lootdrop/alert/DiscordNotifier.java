package com.omiranimsath.lootdrop.alert;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.boot.http.client.HttpRedirects;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/** Posts alerts to a user's Discord channel through their webhook. */
@Component
public class DiscordNotifier {

    /** The only accepted form, the same as settings accept: /api/webhooks/{id}/{token}. */
    private static final Pattern WEBHOOK = Pattern.compile(
            "^https://discord\\.com(/api/webhooks/\\d{1,20}/[A-Za-z0-9_-]{1,100})$");
    private static final int GREEN = 0x22C55E;

    private final RestClient http;
    private final URI discordBaseUrl;

    public DiscordNotifier(RestClient.Builder builder, NotificationProperties properties) {
        HttpClientSettings settings = HttpClientSettings.defaults()
                .withTimeouts(Duration.ofSeconds(3), Duration.ofSeconds(10))
                .withRedirects(HttpRedirects.DONT_FOLLOW);
        // HTTP/1.1: over plain http (tests), Java's client would otherwise try to upgrade the
        // connection to HTTP/2 mid-request, which loses POST bodies on some servers.
        this.http = builder
                .requestFactory(ClientHttpRequestFactoryBuilder.jdk()
                        .withHttpClientCustomizer(client -> client.version(HttpClient.Version.HTTP_1_1))
                        .build(settings))
                .defaultHeader(HttpHeaders.USER_AGENT, "LootDrop/0.1 (+https://github.com/lootdrop-org/LootDrop)")
                .build();
        this.discordBaseUrl = properties.discordBaseUrl();
    }

    /**
     * @throws DeliveryException permanent for an invalid or deleted webhook, temporary for rate
     *                           limits, Discord errors and network problems
     */
    public void send(String webhookUrl, AlertMessage message) {
        Matcher matcher = WEBHOOK.matcher(webhookUrl);
        if (!matcher.matches()) {
            throw new DeliveryException("Not a Discord webhook URL", true);
        }
        // Only the path of the stored URL is used, appended to the configured Discord address.
        // Even a tampered database row can't make the server post somewhere else.
        String base = discordBaseUrl.toString();
        URI target = URI.create((base.endsWith("/") ? base.substring(0, base.length() - 1) : base) + matcher.group(1));
        HttpStatusCode status;
        try {
            status = http.post().uri(target)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body(message))
                    .retrieve()
                    .toBodilessEntity()
                    .getStatusCode();
        } catch (RestClientResponseException e) {
            // 429: rate limited; 5xx: Discord's own problem. Both can pass. Other 4xx mean the
            // webhook was deleted or is wrong, which trying again can't fix.
            boolean retryable = e.getStatusCode().isSameCodeAs(HttpStatus.TOO_MANY_REQUESTS)
                    || e.getStatusCode().is5xxServerError();
            throw new DeliveryException("Discord answered " + e.getStatusCode().value()
                    + (retryable ? "" : " (webhook invalid or deleted)"), !retryable, e);
        } catch (RestClientException e) {
            // Not e.getMessage(): it contains the request URL, and so the webhook's secret token,
            // which would end up in the notification row and the logs.
            throw new DeliveryException("Discord could not be reached (" + rootCause(e).getClass().getSimpleName() + ")",
                    false, e);
        }
        if (!status.is2xxSuccessful()) {
            // A redirect, which is never followed: alerts only go to the configured Discord host.
            throw new DeliveryException("Discord answered " + status.value() + " (not followed)", true);
        }
    }

    private static Throwable rootCause(Throwable e) {
        Throwable cause = e;
        while (cause.getCause() != null && cause.getCause() != cause) {
            cause = cause.getCause();
        }
        return cause;
    }

    private static Map<String, Object> body(AlertMessage message) {
        Map<String, Object> embed = new LinkedHashMap<>();
        embed.put("title", message.title());
        if (message.link() != null) {
            embed.put("url", message.link());
        }
        embed.put("description", message.text());
        embed.put("color", GREEN);
        if (message.imageUrl() != null) {
            embed.put("thumbnail", Map.of("url", message.imageUrl()));
        }
        List<Map<String, Object>> fields = new ArrayList<>();
        if (message.storeUrl() != null) {
            fields.add(Map.of("name", "Store", "value", message.storeUrl()));
        }
        if (!fields.isEmpty()) {
            embed.put("fields", fields);
        }
        // allowed_mentions: none, so a game name can never ping @everyone.
        return Map.of("username", "LootDrop", "embeds", List.of(embed), "allowed_mentions", Map.of("parse", List.of()));
    }
}
