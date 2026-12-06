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
    /** LootDrop's violet accent from the dark theme: most people use Discord in dark mode. */
    private static final int VIOLET = 0xA78BFA;
    // Discord refuses a whole post (400) if an embed goes over its limits.
    private static final int MAX_TITLE = 256;
    private static final int MAX_FIELD_NAME = 256;
    private static final int MAX_FIELD_VALUE = 1024;
    private static final int MAX_FIELDS = 25;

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

    /**
     * One embed, as the brief designs it: the title linking to the game page, the cover as
     * thumbnail, Was, Now, Discount and Lowest tracked as fields, the store link, the violet
     * accent and a "LootDrop" footer.
     */
    static Map<String, Object> body(AlertMessage message) {
        Map<String, Object> embed = new LinkedHashMap<>();
        embed.put("title", limit(message.title(), MAX_TITLE));
        if (message.link() != null) {
            embed.put("url", message.link());
        }
        String description = description(message);
        if (!description.isEmpty()) {
            embed.put("description", description);
        }
        embed.put("color", VIOLET);
        if (message.imageUrl() != null) {
            embed.put("thumbnail", Map.of("url", message.imageUrl()));
        }
        List<Map<String, Object>> fields = message.details().stream()
                .limit(MAX_FIELDS)
                .map(detail -> Map.<String, Object>of(
                        "name", limit(detail.label(), MAX_FIELD_NAME),
                        "value", limit(detail.value(), MAX_FIELD_VALUE),
                        "inline", true))
                .toList();
        if (!fields.isEmpty()) {
            embed.put("fields", fields);
        }
        embed.put("footer", Map.of("text", "LootDrop"));
        // allowed_mentions: none, so a game name can never ping @everyone.
        return Map.of("username", "LootDrop", "embeds", List.of(embed), "allowed_mentions", Map.of("parse", List.of()));
    }

    /**
     * The links, as Discord markdown. The fields carry the prices, so only an alert without any
     * (a test alert) needs its sentence here too.
     */
    private static String description(AlertMessage message) {
        List<String> parts = new ArrayList<>();
        if (message.details().isEmpty() && !message.text().isEmpty()) {
            parts.add(message.text());
        }
        List<String> links = new ArrayList<>();
        if (message.link() != null && !message.link().equals(message.storeUrl())) {
            links.add("[View in LootDrop](" + message.link() + ")");
        }
        if (message.storeUrl() != null) {
            links.add("[Open the store page](" + message.storeUrl() + ")");
        }
        if (!links.isEmpty()) {
            parts.add(String.join(" · ", links));
        }
        return String.join("\n\n", parts);
    }

    private static String limit(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max - 1) + "…";
    }
}