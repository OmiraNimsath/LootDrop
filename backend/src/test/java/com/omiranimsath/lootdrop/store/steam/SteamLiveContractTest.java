package com.omiranimsath.lootdrop.store.steam;

import static org.assertj.core.api.Assertions.assertThat;

import com.omiranimsath.lootdrop.store.GameDetails;
import com.omiranimsath.lootdrop.store.PriceLookup;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.web.client.RestClient;

/**
 * Calls the real Steam API to check that it still matches what our fixtures assume.
 * Skipped by default (CI never calls Steam). Run it by hand, for example before refreshing the
 * fixtures:
 *
 * <pre>./mvnw test -Dtest=SteamLiveContractTest -Dsteam.live=true</pre>
 *
 * It makes three requests, two seconds apart, to stay polite. It checks shapes, not prices,
 * because prices change.
 */
@EnabledIfSystemProperty(named = "steam.live", matches = "true")
class SteamLiveContractTest {

    private final SteamStoreClient client = new SteamStoreClient(RestClient.builder(), new SteamProperties(
            "https://store.steampowered.com", 50, Duration.ofSeconds(3), Duration.ofSeconds(10),
            "LootDrop/0.1 (+https://github.com/lootdrop-org/LootDrop)"));

    @BeforeEach
    void bePolite() throws InterruptedException {
        Thread.sleep(2_000);
    }

    @Test
    void paidGameHasUsdPriceInSriLanka() {
        GameDetails game = client.fetchDetails("1245620", "LK").orElseThrow();

        assertThat(game.name()).isEqualTo("ELDEN RING");
        assertThat(game.price()).isNotNull();
        assertThat(game.price().currency()).isEqualTo("USD");
        assertThat(game.price().finalMinor()).isPositive();
    }

    @Test
    void batchedPricesKeepAllThreeOutcomes() {
        Map<String, PriceLookup> prices = client.fetchPrices(List.of("1245620", "730", "1"), "LK");

        assertThat(prices.get("1245620")).isInstanceOf(PriceLookup.Priced.class);
        assertThat(prices.get("730")).isInstanceOf(PriceLookup.Unpriced.class);
        assertThat(prices.get("1")).isInstanceOf(PriceLookup.NotFound.class);
    }

    @Test
    void searchFindsGamesByName() {
        assertThat(client.search("hades", "LK")).extracting("name").contains("Hades II");
    }
}
