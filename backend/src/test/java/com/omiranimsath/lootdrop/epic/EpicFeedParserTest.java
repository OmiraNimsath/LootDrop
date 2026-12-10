package com.omiranimsath.lootdrop.epic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.omiranimsath.lootdrop.support.Fixtures;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Contract test: Epic's real feed, recorded on 2026-12-06, read the way LootDrop reads it. */
class EpicFeedParserTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final JsonNode LIVE = JSON.readTree(Fixtures.read("epic/free-games-promotions-lk.json"));
    private static final Instant RECORDED = Instant.parse("2026-12-06T15:30:00Z");
    /** When free-games-promotions-lk-revealed.json was recorded. */
    private static final Instant REVEALED = Instant.parse("2026-12-10T16:11:00Z");

    @Test
    void findsTheOneGameFreeNowAmongTheTwelveListed() {
        EpicFeed feed = EpicFeedParser.parse(LIVE, RECORDED);

        assertThat(feed.freeNow()).singleElement().satisfies(game -> {
            assertThat(game.title()).isEqualTo("Strange Antiquities");
            assertThat(game.epicKey()).isEqualTo("ca2e8ee2cacc4b69abd275a50422b010:72bd05148adb4e2cacb8b2efaa4c0297");
            assertThat(game.offerType()).isEqualTo("BASE_GAME");
            assertThat(game.storeUrl()).isEqualTo("https://store.epicgames.com/en-US/p/strange-antiquities-e37660");
            assertThat(game.imageUrl()).endsWith("strange-antiquities-1kl5s.png"); // the wide image
            assertThat(game.normalPriceMinor()).isEqualTo(839);
            assertThat(game.currency()).isEqualTo("USD");
            assertThat(game.startsAt()).isEqualTo("2026-12-03T16:00:00Z");
            assertThat(game.endsAt()).isEqualTo("2026-12-10T16:00:00Z");
        });
    }

    @Test
    void comingNextIsOnlyTheUpcomingFreeOneNotTheUpcomingSales() {
        EpicFeed feed = EpicFeedParser.parse(LIVE, RECORDED);

        // Four more games have upcoming promotions, but at 20-55% off: discountPercentage is what
        // you pay, so only 0 means free.
        assertThat(feed.comingNext()).singleElement().satisfies(game -> {
            assertThat(game.title()).isEqualTo("Mystery Game 1 - Holiday Sale 2026");
            assertThat(game.offerType()).isEqualTo("OTHERS");
            // A teaser has no store page yet.
            assertThat(game.storeUrl()).isEqualTo("https://store.epicgames.com/en-US/free-games");
            assertThat(game.normalPriceMinor()).isNull();
            assertThat(game.startsAt()).isEqualTo("2026-12-10T16:00:00Z");
        });
    }

    @Test
    void aRevealedMysteryGameIsTheSameOfferWithItsRealNameAndAStorePage() {
        JsonNode revealed = JSON.readTree(Fixtures.read("epic/free-games-promotions-lk-revealed.json"));

        EpicFeed feed = EpicFeedParser.parse(revealed, REVEALED);

        assertThat(feed.freeNow()).singleElement().satisfies(game -> {
            assertThat(game.title()).isEqualTo("Skull and Bones Deluxe Edition");
            // The same offer as "Mystery Game 1" in the feed of 6 Dec, still OTHERS.
            assertThat(game.epicKey()).isEqualTo("d5241c76f178492ea1540fce45616757:641526672f1141f68b0c0d2ae293e523");
            assertThat(game.offerType()).isEqualTo("OTHERS");
            assertThat(game.storeUrl()).isEqualTo("https://store.epicgames.com/en-US/p/skull-and-bones--deluxe-edition");
            assertThat(game.startsAt()).isEqualTo("2026-12-10T16:00:00Z");
            assertThat(game.endsAt()).isEqualTo("2026-12-17T16:00:00Z");
        });
        assertThat(feed.comingNext()).singleElement().satisfies(game -> {
            assertThat(game.title()).isEqualTo("Mystery Game 2 - Holiday Sale 2026");
            assertThat(game.storeUrl()).isEqualTo("https://store.epicgames.com/en-US/free-games");
        });
    }

    @Test
    void aSaleAt70PercentOffIsNotFree() {
        EpicFeed feed = EpicFeedParser.parse(LIVE, RECORDED);

        assertThat(feed.freeNow()).extracting(EpicPromotion::title).doesNotContain("TerraScape");
    }

    @Test
    void aPromotionIsFreeNowOnlyBetweenItsDates() {
        assertThat(EpicFeedParser.parse(LIVE, Instant.parse("2026-12-03T15:59:59Z")).freeNow()).isEmpty();
        assertThat(EpicFeedParser.parse(LIVE, Instant.parse("2026-12-03T16:00:00Z")).freeNow()).hasSize(1);
        assertThat(EpicFeedParser.parse(LIVE, Instant.parse("2026-12-10T16:00:00Z")).freeNow()).isEmpty();
    }

    @Test
    void fallsBackThroughTheSlugFieldsAndRejectsOddOnes() {
        assertThat(EpicFeedParser.slug(JSON.readTree("""
                {"catalogNs": {"mappings": []}, "offerMappings": [{"pageSlug": "from-offer", "pageType": "offer"}]}""")))
                .isEqualTo("from-offer");
        assertThat(EpicFeedParser.slug(JSON.readTree("""
                {"catalogNs": {"mappings": []}, "productSlug": "some-game/home"}"""))).isEqualTo("some-game");
        // "[]" is what the live feed has for a teaser; a slug with odd characters isn't used either.
        assertThat(EpicFeedParser.slug(JSON.readTree("{\"productSlug\": \"[]\"}"))).isNull();
        assertThat(EpicFeedParser.slug(JSON.readTree("{\"productSlug\": \"../evil?x=1\"}"))).isNull();
    }

    @Test
    void ignoresImagesThatAreNotHttps() {
        JsonNode feed = JSON.readTree("""
                {"data": {"Catalog": {"searchStore": {"elements": [{
                  "title": "Game", "id": "o1", "namespace": "n1", "offerType": "BASE_GAME",
                  "keyImages": [{"type": "OfferImageWide", "url": "javascript:alert(1)"}],
                  "price": {"totalPrice": {"discountPrice": 0, "originalPrice": 999, "currencyCode": "USD"}},
                  "promotions": {"promotionalOffers": [{"promotionalOffers": [{
                    "startDate": "2026-12-01T00:00:00.000Z", "endDate": "2026-12-08T00:00:00.000Z",
                    "discountSetting": {"discountType": "PERCENTAGE", "discountPercentage": 0}}]}],
                    "upcomingPromotionalOffers": []}
                }]}}}}""");

        EpicPromotion game = EpicFeedParser.parse(feed, RECORDED).freeNow().getFirst();
        assertThat(game.imageUrl()).isNull();
        assertThat(game.storeUrl()).isEqualTo("https://store.epicgames.com/en-US/free-games");
    }

    @Test
    void somethingThatIsNotTheFeedIsAnError() {
        assertThatIllegalArgumentException().isThrownBy(() -> EpicFeedParser.parse(JSON.readTree("{\"errors\": []}"), RECORDED));
    }
}
