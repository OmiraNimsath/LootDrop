package com.omiranimsath.lootdrop.store.steam;

import com.omiranimsath.lootdrop.store.GameDetails;
import com.omiranimsath.lootdrop.store.Price;
import com.omiranimsath.lootdrop.store.PriceLookup;
import com.omiranimsath.lootdrop.store.SearchHit;
import com.omiranimsath.lootdrop.store.Store;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;

/**
 * Reads Steam's unofficial store API responses. The API is undocumented and can change, so
 * every field is read defensively: a missing or oddly typed field gives "no value" instead of
 * an exception. Shapes were checked against live responses on 2026-12-05; see
 * src/test/resources/fixtures/steam/README.md.
 */
final class SteamJson {

    private static final Logger log = LoggerFactory.getLogger(SteamJson.class);

    private SteamJson() {
    }

    /** Parses {@code /api/appdetails?appids={appId}}: {@code { "<appId>": { "success": ..., "data": {...} } }}. */
    static Optional<GameDetails> parseAppDetails(JsonNode body, String appId) {
        JsonNode entry = body.path(appId);
        if (!entry.path("success").asBoolean(false)) {
            return Optional.empty();
        }
        JsonNode data = entry.path("data");
        String name = text(data, "name");
        if (name == null) {
            log.warn("Steam app {} reported success but has no name; treating it as not found", appId);
            return Optional.empty();
        }

        JsonNode releaseDate = data.path("release_date");
        return Optional.of(new GameDetails(
                Store.STEAM,
                appId,
                name,
                textOr(data, "type", "unknown"),
                text(data, "header_image"),
                storeUrl(appId),
                data.path("is_free").asBoolean(false),
                releaseDate.path("coming_soon").asBoolean(false),
                text(releaseDate, "date"),
                parsePrice(data.path("price_overview"))));
    }

    /**
     * Parses one app's entry from a batched {@code filters=price_overview} response.
     * Quirk: when an app has no price (free or unreleased), Steam sends {@code "data": []},
     * an empty array instead of an object. {@code path()} on an array returns a "missing" node,
     * so that case falls through to {@link PriceLookup.Unpriced}.
     */
    static PriceLookup parsePriceLookup(JsonNode entry) {
        if (!entry.path("success").asBoolean(false)) {
            return new PriceLookup.NotFound();
        }
        Price price = parsePrice(entry.path("data").path("price_overview"));
        return price == null ? new PriceLookup.Unpriced() : new PriceLookup.Priced(price);
    }

    /** Parses {@code /api/storesearch}: {@code { "total": n, "items": [ {id, name, tiny_image, price}, ... ] }}. */
    static List<SearchHit> parseSearch(JsonNode body) {
        List<SearchHit> hits = new ArrayList<>();
        for (JsonNode item : body.path("items")) {
            JsonNode id = item.path("id");
            String name = text(item, "name");
            if (!id.isIntegralNumber() || name == null) {
                continue; // skip entries we cannot identify
            }
            String appId = Long.toString(id.asLong());
            hits.add(new SearchHit(Store.STEAM, appId, name, text(item, "tiny_image"), parsePrice(item.path("price"))));
        }
        return hits;
    }

    /**
     * Parses a {@code price_overview} (or a search result's {@code price}) object.
     * Returns null if the object is absent or lacks a currency or final price.
     */
    static @Nullable Price parsePrice(JsonNode overview) {
        String currency = text(overview, "currency");
        JsonNode finalNode = overview.path("final");
        if (currency == null || !finalNode.isIntegralNumber()) {
            return null;
        }
        long finalMinor = finalNode.asLong();
        long initialMinor = overview.path("initial").asLong(finalMinor);

        // Search results have no discount_percent, so work it out from the two prices.
        int discountPercent = overview.has("discount_percent")
                ? overview.path("discount_percent").asInt(0)
                : percentOff(initialMinor, finalMinor);

        try {
            return new Price(currency, initialMinor, finalMinor, discountPercent);
        } catch (IllegalArgumentException e) {
            log.warn("Ignoring invalid Steam price {}: {}", overview, e.getMessage());
            return null;
        }
    }

    static String storeUrl(String appId) {
        return "https://store.steampowered.com/app/" + appId + "/";
    }

    private static int percentOff(long initialMinor, long finalMinor) {
        if (initialMinor <= 0 || finalMinor >= initialMinor) {
            return 0;
        }
        return (int) Math.round(100.0 * (initialMinor - finalMinor) / initialMinor);
    }

    private static @Nullable String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        if (!value.isString() || value.stringValue().isBlank()) {
            return null;
        }
        return value.stringValue();
    }

    private static String textOr(JsonNode node, String field, String fallback) {
        String value = text(node, field);
        return value == null ? fallback : value;
    }
}
