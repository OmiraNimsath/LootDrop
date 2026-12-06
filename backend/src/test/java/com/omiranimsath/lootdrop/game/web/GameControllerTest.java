package com.omiranimsath.lootdrop.game.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import com.omiranimsath.lootdrop.account.AppUser;
import com.omiranimsath.lootdrop.account.RegionResolver;
import com.omiranimsath.lootdrop.account.SignedInUser;
import com.omiranimsath.lootdrop.game.Game;
import com.omiranimsath.lootdrop.game.GameLookupService;
import com.omiranimsath.lootdrop.game.GameNotFoundException;
import com.omiranimsath.lootdrop.game.GameProperties;
import com.omiranimsath.lootdrop.game.InvalidGameLinkException;
import com.omiranimsath.lootdrop.game.UnknownGameException;
import com.omiranimsath.lootdrop.price.PriceHistory;
import com.omiranimsath.lootdrop.price.PriceHistoryService;
import com.omiranimsath.lootdrop.price.PriceRange;
import com.omiranimsath.lootdrop.price.PriceSnapshot;
import com.omiranimsath.lootdrop.security.SecurityConfig;
import com.omiranimsath.lootdrop.store.GameDetails;
import com.omiranimsath.lootdrop.store.GameStoreUnavailableException;
import com.omiranimsath.lootdrop.store.Price;
import com.omiranimsath.lootdrop.store.SearchHit;
import com.omiranimsath.lootdrop.store.Store;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * Web layer only: JSON in and out, validation and error responses. The service is a mock.
 * The real security rules apply: these endpoints are public, but a POST still needs a CSRF token.
 */
@WebMvcTest(GameController.class)
@Import({GameControllerTest.Config.class, SecurityConfig.class})
class GameControllerTest {

    /** A @WebMvcTest slice skips @ConfigurationProperties records, so register the one the controller needs. */
    @TestConfiguration
    @EnableConfigurationProperties(GameProperties.class)
    static class Config {
    }

    private static final String LINK = "https://store.steampowered.com/app/1174180/Red_Dead_Redemption_2/";
    private static final GameDetails RDR2 = new GameDetails(Store.STEAM, "1174180", "Red Dead Redemption 2", "game",
            "https://cdn.example/header.jpg", "https://store.steampowered.com/app/1174180/", false, false,
            "5 Dec, 2019", new Price("USD", 5999, 1499, 75));

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private GameLookupService lookup;

    @MockitoBean
    private RegionResolver regions;

    @MockitoBean
    private PriceHistoryService history;

    @BeforeEach
    void visitorsSeeTheDefaultRegion() {
        when(regions.regionFor(null)).thenReturn("LK");
    }

    private MvcTestResult postResolve(String json) {
        return mvc.post().uri("/games/resolve").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json).exchange();
    }

    @Nested
    class Resolve {

        @Test
        void returnsThePreviewForALink() {
            when(lookup.preview(LINK, "LK")).thenReturn(RDR2);

            assertThat(postResolve("""
                    { "url": "%s" }""".formatted(LINK)))
                    .hasStatusOk()
                    .bodyJson().isLenientlyEqualTo("""
                            {
                              "store": "STEAM",
                              "storeGameId": "1174180",
                              "name": "Red Dead Redemption 2",
                              "type": "game",
                              "headerImageUrl": "https://cdn.example/header.jpg",
                              "storeUrl": "https://store.steampowered.com/app/1174180/",
                              "free": false,
                              "comingSoon": false,
                              "releaseDateText": "5 Dec, 2019",
                              "price": { "currency": "USD", "initialMinor": 5999, "finalMinor": 1499, "discountPercent": 75 },
                              "country": "LK"
                            }""");
        }

        @Test
        void aSignedInUserSeesPricesForTheirOwnRegion() {
            AppUser user = new AppUser("ana@example.com", "{bcrypt}hash", "Ana", "US", Instant.EPOCH);
            ReflectionTestUtils.setField(user, "id", 7L);
            SignedInUser ana = new SignedInUser(user);
            when(regions.regionFor(ana)).thenReturn("US");
            when(lookup.preview("1174180", "US")).thenReturn(RDR2);

            assertThat(mvc.post().uri("/games/resolve").with(user(ana)).with(csrf())
                    .contentType(MediaType.APPLICATION_JSON).content("{ \"appId\": 1174180 }"))
                    .hasStatusOk();
            verify(lookup).preview("1174180", "US");
        }

        @Test
        void acceptsANumericAppId() {
            when(lookup.preview("1174180", "LK")).thenReturn(RDR2);

            assertThat(postResolve("""
                    { "appId": 1174180 }""")).hasStatusOk();
            verify(lookup).preview("1174180", "LK");
        }

        @Test
        void freeGameHasNullPrice() {
            GameDetails free = new GameDetails(Store.STEAM, "730", "Counter-Strike 2", "game", null,
                    "https://store.steampowered.com/app/730/", true, false, "21 Aug, 2012", null);
            when(lookup.preview("730", "LK")).thenReturn(free);

            assertThat(postResolve("""
                    { "appId": 730 }""")).hasStatusOk().bodyJson().extractingPath("$.price").isNull();
        }

        @Test
        void rejectsBothFieldsAtOnce() {
            assertThat(postResolve("""
                    { "url": "%s", "appId": 1174180 }""".formatted(LINK)))
                    .hasStatus(400)
                    .hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
            verifyNoInteractions(lookup);
        }

        @Test
        void rejectsAnEmptyBody() {
            assertThat(postResolve("{}")).hasStatus(400).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
            assertThat(postResolve("""
                    { "url": "   " }""")).hasStatus(400);
            verifyNoInteractions(lookup);
        }

        @Test
        void worksWithoutSigningInButNeedsACsrfToken() {
            when(lookup.preview("1174180", "LK")).thenReturn(RDR2);

            assertThat(mvc.post().uri("/games/resolve").contentType(MediaType.APPLICATION_JSON).content("""
                    { "appId": 1174180 }"""))
                    .hasStatus(403)
                    .bodyJson().extractingPath("$.code").isEqualTo("CSRF_TOKEN_INVALID");
            verifyNoInteractions(lookup);
        }

        @Test
        void rejectsMalformedJson() {
            assertThat(postResolve("{ not json")).hasStatus(400).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
        }

        @Test
        void invalidLinkIs400WithCode() {
            when(lookup.preview(any(), any())).thenThrow(new InvalidGameLinkException());

            assertThat(postResolve("""
                    { "url": "https://example.com" }"""))
                    .hasStatus(400)
                    .hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
                    .bodyJson().extractingPath("$.code").isEqualTo("INVALID_GAME_LINK");
        }

        @Test
        void unknownGameIs404WithCode() {
            when(lookup.preview(any(), any())).thenThrow(new GameNotFoundException(Store.STEAM, "1"));

            assertThat(postResolve("""
                    { "appId": 1 }"""))
                    .hasStatus(404)
                    .bodyJson().extractingPath("$.code").isEqualTo("GAME_NOT_FOUND");
        }

        @Test
        void storeOutageIs503WithRetryAfter() {
            when(lookup.preview(any(), any())).thenThrow(new GameStoreUnavailableException("down", null, true));

            assertThat(postResolve("""
                    { "appId": 1174180 }"""))
                    .hasStatus(503)
                    .hasHeader("Retry-After", "30")
                    .bodyJson().extractingPath("$.code").isEqualTo("STORE_UNAVAILABLE");
        }
    }

    @Nested
    class Search {

        @Test
        void returnsItems() {
            when(lookup.search("hades", "LK")).thenReturn(List.of(
                    new SearchHit(Store.STEAM, "1145350", "Hades II", "https://cdn.example/t.jpg",
                            new Price("USD", 1049, 1049, 0))));

            assertThat(mvc.get().uri("/games/search?q=hades"))
                    .hasStatusOk()
                    .bodyJson().isLenientlyEqualTo("""
                            { "items": [ {
                                "store": "STEAM", "storeGameId": "1145350", "name": "Hades II",
                                "imageUrl": "https://cdn.example/t.jpg",
                                "price": { "currency": "USD", "initialMinor": 1049, "finalMinor": 1049, "discountPercent": 0 }
                            } ] }""");
        }

        @Test
        void rejectsTooShortOrMissingQuery() {
            assertThat(mvc.get().uri("/games/search?q=h")).hasStatus(400).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
            assertThat(mvc.get().uri("/games/search")).hasStatus(400).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
            verifyNoInteractions(lookup);
        }
    }

    @Nested
    class Prices {

        private static final Instant T0 = Instant.parse("2026-11-01T00:00:00Z");

        private PriceHistory historyOf(String country) {
            Game game = new Game(RDR2, T0);
            ReflectionTestUtils.setField(game, "id", 3L);
            PriceSnapshot onSale = new PriceSnapshot(game, country, new Price("USD", 5999, 1499, 75), T0);
            PriceSnapshot offSale = new PriceSnapshot(game, country, null, T0.plusSeconds(86_400));
            return new PriceHistory(game, country, List.of(onSale, offSale), onSale, T0.plusSeconds(90_000));
        }

        @Test
        void isPublicAndDefaultsTo90DaysInTheVisitorsRegion() {
            when(history.history(3, "LK", PriceRange.DAYS_90)).thenReturn(historyOf("LK"));

            assertThat(mvc.get().uri("/games/3/prices"))
                    .hasStatusOk()
                    .bodyJson().isLenientlyEqualTo("""
                            {
                              "gameId": 3, "countryCode": "LK", "range": "90d",
                              "points": [
                                { "recordedAt": "2026-11-01T00:00:00Z",
                                  "price": { "currency": "USD", "initialMinor": 5999, "finalMinor": 1499, "discountPercent": 75 } },
                                { "recordedAt": "2026-11-02T00:00:00Z", "price": null }
                              ],
                              "lowest": { "recordedAt": "2026-11-01T00:00:00Z", "price": { "finalMinor": 1499 } },
                              "lastCheckedAt": "2026-11-02T01:00:00Z"
                            }""");
        }

        @Test
        void acceptsACountryInAnyCaseAndARange() {
            when(history.history(3, "US", PriceRange.YEAR_1)).thenReturn(historyOf("US"));

            assertThat(mvc.get().uri("/games/3/prices?country=us&range=1y")).hasStatusOk()
                    .bodyJson().extractingPath("$.range").isEqualTo("1y");
            verify(history).history(3, "US", PriceRange.YEAR_1);
        }

        @ParameterizedTest
        // An empty "range=" is not here: Spring treats it as missing and uses the default.
        @ValueSource(strings = {"range=7d", "range=ALL", "country=USA", "country=1"})
        void rejectsBadParameters(String query) {
            assertThat(mvc.get().uri("/games/3/prices?" + query)).hasStatus(400);
            verifyNoInteractions(history);
        }

        @Test
        void anUnknownGameIs404() {
            when(history.history(99, "LK", PriceRange.DAYS_90)).thenThrow(new UnknownGameException(99));

            assertThat(mvc.get().uri("/games/99/prices"))
                    .hasStatus(404)
                    .bodyJson().extractingPath("$.code").isEqualTo("GAME_NOT_FOUND");
        }
    }
}
