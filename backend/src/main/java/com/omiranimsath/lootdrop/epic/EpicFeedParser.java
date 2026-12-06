package com.omiranimsath.lootdrop.epic;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;

/**
 * Reads Epic's free games feed ({@code freeGamesPromotions}). See
 * src/test/resources/fixtures/epic/README.md for what the live feed looks like.
 *
 * <p>The feed lists about a dozen games, most of them simply on sale, so it must be filtered.
 * A promotion makes a game free when its {@code discountPercentage} is 0: Epic counts the
 * percentage of the price you <em>pay</em> (a 70% sale has 30), as the live data shows. "Free now"
 * also needs the final price to be 0 and the promotion to be running.
 */
public final class EpicFeedParser {

    static final String STORE_PAGE = "https://store.epicgames.com/en-US/p/";
    static final String FREE_GAMES_PAGE = "https://store.epicgames.com/en-US/free-games";

    /** A page slug as Epic uses them, for example "strange-antiquities-e37660". Anything else isn't used. */
    private static final Pattern SAFE_SLUG = Pattern.compile("[A-Za-z0-9._-]{1,200}(/[A-Za-z0-9._-]{1,200})?");
    private static final String[] IMAGE_PREFERENCE = {"OfferImageWide", "DieselStoreFrontWide", "Thumbnail", "OfferImageTall"};
    private static final int MAX_TITLE_LENGTH = 300;

    private EpicFeedParser() {
    }

    /**
     * @param now decides which promotions are running
     * @throws IllegalArgumentException if the response isn't the feed at all
     */
    public static EpicFeed parse(JsonNode root, Instant now) {
        JsonNode elements = root.path("data").path("Catalog").path("searchStore").path("elements");
        if (!elements.isArray()) {
            throw new IllegalArgumentException("No data.Catalog.searchStore.elements in the Epic feed");
        }
        List<EpicPromotion> freeNow = new ArrayList<>();
        List<EpicPromotion> comingNext = new ArrayList<>();
        for (JsonNode element : elements) {
            String title = text(element, "title");
            String id = text(element, "id");
            String namespace = text(element, "namespace");
            if (title == null || id == null || namespace == null) {
                continue;
            }
            JsonNode promotions = element.path("promotions");
            for (JsonNode offer : offers(promotions.path("promotionalOffers"))) {
                Window window = freeWindow(offer);
                if (window != null && !window.startsAt.isAfter(now) && now.isBefore(window.endsAt)
                        && finalPrice(element) == 0) {
                    freeNow.add(promotion(element, namespace, id, title, window));
                }
            }
            for (JsonNode offer : offers(promotions.path("upcomingPromotionalOffers"))) {
                Window window = freeWindow(offer);
                if (window != null && window.startsAt.isAfter(now)) {
                    comingNext.add(promotion(element, namespace, id, title, window));
                }
            }
        }
        return new EpicFeed(freeNow, comingNext);
    }

    private record Window(Instant startsAt, Instant endsAt) {
    }

    /** The offers inside the feed's nested lists: promotionalOffers[].promotionalOffers[]. */
    private static List<JsonNode> offers(JsonNode groups) {
        List<JsonNode> offers = new ArrayList<>();
        for (JsonNode group : groups) {
            for (JsonNode offer : group.path("promotionalOffers")) {
                offers.add(offer);
            }
        }
        return offers;
    }

    /** The promotion's dates, if it makes the game free (you pay 0%). */
    private static @Nullable Window freeWindow(JsonNode offer) {
        JsonNode percentage = offer.path("discountSetting").path("discountPercentage");
        if (!percentage.isNumber() || percentage.asInt() != 0) {
            return null;
        }
        Instant startsAt = instant(offer, "startDate");
        Instant endsAt = instant(offer, "endDate");
        return startsAt == null || endsAt == null || !endsAt.isAfter(startsAt) ? null : new Window(startsAt, endsAt);
    }

    /** The price after the promotion; -1 if the feed doesn't say. */
    private static long finalPrice(JsonNode element) {
        JsonNode price = element.path("price").path("totalPrice").path("discountPrice");
        return price.isNumber() ? price.asLong() : -1;
    }

    private static EpicPromotion promotion(JsonNode element, String namespace, String id, String title, Window window) {
        JsonNode total = element.path("price").path("totalPrice");
        Long normalPrice = total.path("originalPrice").isNumber() && total.path("originalPrice").asLong() > 0
                ? total.path("originalPrice").asLong() : null;
        String currency = normalPrice == null ? null : text(total, "currencyCode");
        String slug = slug(element);
        String offerType = text(element, "offerType");
        return new EpicPromotion(namespace + ":" + id,
                title.length() > MAX_TITLE_LENGTH ? title.substring(0, MAX_TITLE_LENGTH) : title,
                offerType == null ? "UNKNOWN" : offerType,
                image(element),
                slug == null ? FREE_GAMES_PAGE : STORE_PAGE + slug,
                currency == null ? null : normalPrice, currency,
                window.startsAt, window.endsAt);
    }

    /**
     * The store page slug: the product page from catalogNs.mappings, then any mapping, then
     * offerMappings, then productSlug. A "mystery game" teaser has none.
     */
    static @Nullable String slug(JsonNode element) {
        for (JsonNode mapping : element.path("catalogNs").path("mappings")) {
            if ("productHome".equals(text(mapping, "pageType")) && safe(text(mapping, "pageSlug"))) {
                return text(mapping, "pageSlug");
            }
        }
        for (JsonNode mappings : List.of(element.path("catalogNs").path("mappings"), element.path("offerMappings"))) {
            for (JsonNode mapping : mappings) {
                if (safe(text(mapping, "pageSlug"))) {
                    return text(mapping, "pageSlug");
                }
            }
        }
        String productSlug = text(element, "productSlug");
        if (productSlug != null && productSlug.endsWith("/home")) {
            productSlug = productSlug.substring(0, productSlug.length() - "/home".length());
        }
        return safe(productSlug) ? productSlug : null;
    }

    /** Only an https image from the feed is used, so a link can't point at anything else. */
    private static @Nullable String image(JsonNode element) {
        for (String type : IMAGE_PREFERENCE) {
            for (JsonNode image : element.path("keyImages")) {
                String url = text(image, "url");
                if (type.equals(text(image, "type")) && url != null && url.startsWith("https://")) {
                    return url;
                }
            }
        }
        return null;
    }

    private static boolean safe(@Nullable String slug) {
        return slug != null && SAFE_SLUG.matcher(slug).matches();
    }

    private static @Nullable Instant instant(JsonNode node, String field) {
        String value = text(node, field);
        try {
            return value == null ? null : Instant.parse(value);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static @Nullable String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isString() && !value.asString().isBlank() ? value.asString().strip() : null;
    }
}
