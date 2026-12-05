package com.omiranimsath.lootdrop.store.steam;

import static org.assertj.core.api.Assertions.assertThat;

import com.omiranimsath.lootdrop.store.Price;
import com.omiranimsath.lootdrop.store.PriceLookup;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Edge cases of Steam's format that the recorded fixtures do not cover. */
class SteamJsonTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private static JsonNode json(String text) {
        return JSON.readTree(text);
    }

    @Test
    void priceWithoutInitialOrDiscountUsesFinalPrice() {
        Price price = SteamJson.parsePrice(json("""
                { "currency": "USD", "final": 999 }"""));

        assertThat(price).isEqualTo(new Price("USD", 999, 999, 0));
    }

    @Test
    void priceWithoutCurrencyOrFinalIsIgnored() {
        assertThat(SteamJson.parsePrice(json("""
                { "final": 999 }"""))).isNull();
        assertThat(SteamJson.parsePrice(json("""
                { "currency": "USD", "final": "9.99" }"""))).isNull();
        assertThat(SteamJson.parsePrice(json("{}"))).isNull();
    }

    @Test
    void impossiblePriceIsIgnoredRatherThanThrown() {
        assertThat(SteamJson.parsePrice(json("""
                { "currency": "USD", "initial": 999, "final": 999, "discount_percent": 150 }"""))).isNull();
    }

    @Test
    void searchPriceDiscountIsWorkedOutFromThePrices() {
        Price price = SteamJson.parsePrice(json("""
                { "currency": "USD", "initial": 5999, "final": 1499 }"""));

        assertThat(price.discountPercent()).isEqualTo(75);
    }

    @Test
    void missingEntryInBatchIsNotFound() {
        assertThat(SteamJson.parsePriceLookup(json("{}").path("12345"))).isEqualTo(new PriceLookup.NotFound());
    }

    @Test
    void successWithoutNameIsTreatedAsNotFound() {
        JsonNode body = json("""
                { "42": { "success": true, "data": { "type": "game" } } }""");

        assertThat(SteamJson.parseAppDetails(body, "42")).isEmpty();
    }

    @Test
    void successWithArrayDataIsTreatedAsNotFound() {
        JsonNode body = json("""
                { "42": { "success": true, "data": [] } }""");

        assertThat(SteamJson.parseAppDetails(body, "42")).isEmpty();
    }

    @Test
    void searchSkipsItemsWithoutIdOrName() {
        JsonNode body = json("""
                { "items": [ { "name": "No id" }, { "id": 7 }, { "id": 8, "name": "Valid" } ] }""");

        assertThat(SteamJson.parseSearch(body)).singleElement()
                .satisfies(hit -> assertThat(hit.storeGameId()).isEqualTo("8"));
    }

    @Test
    void searchWithoutItemsIsEmpty() {
        assertThat(SteamJson.parseSearch(json("{}"))).isEmpty();
    }
}
