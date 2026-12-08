package com.omiranimsath.lootdrop.watch.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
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
import com.omiranimsath.lootdrop.price.PriceTracker;
import com.omiranimsath.lootdrop.security.SecurityConfig;
import com.omiranimsath.lootdrop.support.TestGames;
import com.omiranimsath.lootdrop.watch.AlreadyWatchingException;
import com.omiranimsath.lootdrop.watch.NoPriceForTargetException;
import com.omiranimsath.lootdrop.watch.Watch;
import com.omiranimsath.lootdrop.watch.WatchLimitReachedException;
import com.omiranimsath.lootdrop.watch.WatchNotFoundException;
import com.omiranimsath.lootdrop.watch.WatchRules;
import com.omiranimsath.lootdrop.watch.WatchService;
import com.omiranimsath.lootdrop.watch.WatchSort;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** The web layer with the real security rules. The services are mocks. */
@WebMvcTest(WatchController.class)
@Import(SecurityConfig.class)
class WatchControllerTest {

    private static final Instant T0 = Instant.parse("2026-12-06T08:00:00Z");
    private static final String ADD_ELDEN_RING = """
            { "game": { "appId": 1245620 }, "rules": { "anyDiscount": true } }""";

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private WatchService watches;

    @MockitoBean
    private GameLookupService lookup;

    @MockitoBean
    private RegionResolver regions;

    private final SignedInUser ana = signedIn(7);

    @BeforeEach
    void anaIsInSriLanka() {
        when(regions.regionFor(any())).thenReturn("LK");
    }

    private static SignedInUser signedIn(long id) {
        AppUser user = new AppUser("ana@example.com", "{bcrypt}hash", "Ana", "LK", T0);
        ReflectionTestUtils.setField(user, "id", id);
        return new SignedInUser(user);
    }

    /** A saved watch on ELDEN RING, as the service would return it. */
    private static Watch savedWatch(long id, WatchRules rules, String targetCurrency) {
        Game game = new Game(TestGames.ELDEN_RING, T0);
        ReflectionTestUtils.setField(game, "id", 3L);
        PriceTracker tracker = new PriceTracker(game, "LK", T0);
        tracker.recordCheck(TestGames.ELDEN_RING.price(), T0, T0.plusSeconds(3600));
        Watch watch = new Watch(7, tracker, rules, targetCurrency, T0);
        ReflectionTestUtils.setField(watch, "id", id);
        return watch;
    }

    private MvcTestResult post(String json) {
        return mvc.post().uri("/watches").with(user(ana)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(json).exchange();
    }

    @Test
    void everyEndpointNeedsSignIn() {
        assertThat(mvc.get().uri("/watches")).hasStatus(401);
        assertThat(mvc.get().uri("/watches/1")).hasStatus(401);
        assertThat(mvc.post().uri("/watches").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(ADD_ELDEN_RING)).hasStatus(401);
        assertThat(mvc.delete().uri("/watches/1").with(csrf())).hasStatus(401);
        verifyNoInteractions(watches, lookup);
    }

    @Nested
    class Create {

        @Test
        void returns201WithTheWatchAndItsAddress() {
            WatchRules rules = new WatchRules(true, null, null, false, false);
            when(lookup.preview("1245620", "LK")).thenReturn(TestGames.ELDEN_RING);
            when(watches.create(7, TestGames.ELDEN_RING, "LK", rules)).thenReturn(savedWatch(12, rules, null));

            assertThat(post(ADD_ELDEN_RING))
                    .hasStatus(201)
                    .hasHeader("Location", "http://localhost/watches/12")
                    .bodyJson().isLenientlyEqualTo("""
                            {
                              "id": 12,
                              "game": { "id": 3, "store": "STEAM", "storeGameId": "1245620", "name": "ELDEN RING",
                                        "free": false, "comingSoon": false },
                              "countryCode": "LK",
                              "price": { "currency": "USD", "initialMinor": 5999, "finalMinor": 5999, "discountPercent": 0 },
                              "lastCheckedAt": "2026-12-06T08:00:00Z",
                              "rules": { "anyDiscount": true, "minDiscountPercent": null, "targetPriceMinor": null,
                                         "targetCurrency": null, "onRelease": false, "freeToKeep": false },
                              "paused": false,
                              "createdAt": "2026-12-06T08:00:00Z"
                            }""");
        }

        @Test
        void missingRulesMeanNo() {
            when(lookup.preview(anyString(), anyString())).thenReturn(TestGames.ELDEN_RING);
            WatchRules expected = new WatchRules(false, null, 2999L, false, false);
            when(watches.create(anyLong(), any(), anyString(), any())).thenReturn(savedWatch(12, expected, "USD"));

            assertThat(post("""
                    { "game": { "url": "https://store.steampowered.com/app/1245620/" },
                      "rules": { "targetPriceMinor": 2999 } }""")).hasStatus(201)
                    .bodyJson().extractingPath("$.rules.targetCurrency").isEqualTo("USD");
            verify(watches).create(7, TestGames.ELDEN_RING, "LK", expected);
        }

        @ParameterizedTest
        @ValueSource(strings = {
                "{ \"rules\": { \"anyDiscount\": true } }",
                "{ \"game\": { \"appId\": 1245620 } }",
                "{ \"game\": { }, \"rules\": { \"anyDiscount\": true } }",
                "{ \"game\": { \"appId\": 1245620, \"url\": \"https://store.steampowered.com/app/1/\" }, \"rules\": { \"anyDiscount\": true } }",
                "{ \"game\": { \"appId\": 1245620 }, \"rules\": { } }",
                "{ \"game\": { \"appId\": 1245620 }, \"rules\": { \"anyDiscount\": false } }",
                "{ \"game\": { \"appId\": 1245620 }, \"rules\": { \"anyDiscount\": true, \"minDiscountPercent\": 20 } }",
                "{ \"game\": { \"appId\": 1245620 }, \"rules\": { \"minDiscountPercent\": 0 } }",
                "{ \"game\": { \"appId\": 1245620 }, \"rules\": { \"minDiscountPercent\": 101 } }",
                "{ \"game\": { \"appId\": 1245620 }, \"rules\": { \"targetPriceMinor\": -1 } }",
                "{ \"game\": { \"appId\": 1245620 }, \"rules\": { \"targetPriceMinor\": 1000000001 } }"
        })
        void rejectsInvalidInputBeforeAskingTheStore(String json) {
            assertThat(post(json)).hasStatus(400).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
            verifyNoInteractions(lookup, watches);
        }

        @Test
        void errorsHaveCodesTheFrontendCanCheck() {
            // doThrow, because when(watches.create(...)) would call the previous stub, which throws.
            when(lookup.preview(anyString(), anyString())).thenReturn(TestGames.ELDEN_RING);

            doThrow(new AlreadyWatchingException()).when(watches).create(anyLong(), any(), anyString(), any());
            assertThat(post(ADD_ELDEN_RING)).hasStatus(409).bodyJson().extractingPath("$.code").isEqualTo("ALREADY_WATCHING");

            doThrow(new WatchLimitReachedException(200)).when(watches).create(anyLong(), any(), anyString(), any());
            assertThat(post(ADD_ELDEN_RING)).hasStatus(409).bodyJson().satisfies(json -> {
                assertThat(json).extractingPath("$.code").isEqualTo("WATCH_LIMIT_REACHED");
                assertThat(json).extractingPath("$.detail").asString().contains("200");
            });

            doThrow(new NoPriceForTargetException()).when(watches).create(anyLong(), any(), anyString(), any());
            assertThat(post(ADD_ELDEN_RING)).hasStatus(422).bodyJson().extractingPath("$.code").isEqualTo("NO_PRICE_FOR_TARGET");
        }

        @Test
        void withoutACsrfTokenIs403() {
            assertThat(mvc.post().uri("/watches").with(user(ana)).contentType(MediaType.APPLICATION_JSON)
                    .content(ADD_ELDEN_RING)).hasStatus(403);
            verifyNoInteractions(lookup, watches);
        }
    }

    @Nested
    class ListWatches {

        @Test
        void returnsAPageNewestFirstByDefault() {
            Watch watch = savedWatch(12, new WatchRules(true, null, null, false, false), null);
            when(watches.list(7, WatchSort.NEWEST, 0, 24)).thenReturn(new PageImpl<>(List.of(watch), PageRequest.of(0, 24), 1));

            assertThat(mvc.get().uri("/watches").with(user(ana)))
                    .hasStatusOk()
                    .bodyJson().isLenientlyEqualTo("""
                            { "items": [ { "id": 12 } ], "page": 0, "size": 24, "totalItems": 1, "totalPages": 1 }""");
        }

        @Test
        void canSortByDiscount() {
            when(watches.list(7, WatchSort.BIGGEST_DISCOUNT, 2, 10)).thenReturn(new PageImpl<>(List.of(), PageRequest.of(2, 10), 0));

            assertThat(mvc.get().uri("/watches?sort=discount&page=2&size=10").with(user(ana))).hasStatusOk();
            verify(watches).list(7, WatchSort.BIGGEST_DISCOUNT, 2, 10);
        }

        @Test
        void canListOneGamesWatchesForTheGamePage() {
            when(watches.list(7, 33L, WatchSort.NEWEST, 0, 24)).thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 24), 0));

            assertThat(mvc.get().uri("/watches?gameId=33").with(user(ana))).hasStatusOk();
            verify(watches).list(7, 33L, WatchSort.NEWEST, 0, 24);
        }

        @ParameterizedTest
        @ValueSource(strings = {"size=0", "size=101", "page=-1", "page=1001", "sort=price", "size=abc", "gameId=0",
                "gameId=x"})
        void rejectsBadParameters(String query) {
            assertThat(mvc.get().uri("/watches?" + query).with(user(ana))).hasStatus(400);
            verify(watches, never()).list(anyLong(), any(), anyInt(), anyInt());
        }
    }

    @Nested
    class SingleWatch {

        @Test
        void anotherUsersOrAMissingWatchIs404() {
            when(watches.find(7, 99)).thenThrow(new WatchNotFoundException());

            assertThat(mvc.get().uri("/watches/99").with(user(ana)))
                    .hasStatus(404)
                    .bodyJson().extractingPath("$.code").isEqualTo("WATCH_NOT_FOUND");
        }

        @Test
        void patchCanPauseWithoutTouchingTheRules() {
            WatchRules rules = new WatchRules(true, null, null, false, false);
            Watch paused = savedWatch(12, rules, null);
            paused.setPaused(true);
            when(watches.update(7, 12, null, true)).thenReturn(paused);

            assertThat(mvc.patch().uri("/watches/12").with(user(ana)).with(csrf())
                    .contentType(MediaType.APPLICATION_JSON).content("{ \"paused\": true }"))
                    .hasStatusOk()
                    .bodyJson().extractingPath("$.paused").isEqualTo(true);
        }

        @Test
        void patchReplacesAllRules() {
            WatchRules rules = new WatchRules(false, 50, null, true, false);
            when(watches.update(eq(7L), eq(12L), any(), any())).thenReturn(savedWatch(12, rules, null));

            assertThat(mvc.patch().uri("/watches/12").with(user(ana)).with(csrf())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{ \"rules\": { \"minDiscountPercent\": 50, \"onRelease\": true } }"))
                    .hasStatusOk();
            verify(watches).update(7, 12, rules, null);
        }

        @ParameterizedTest
        @ValueSource(strings = {"{}", "{ \"rules\": { } }", "{ \"rules\": { \"minDiscountPercent\": 0 } }"})
        void patchRejectsInvalidInput(String json) {
            assertThat(mvc.patch().uri("/watches/12").with(user(ana)).with(csrf())
                    .contentType(MediaType.APPLICATION_JSON).content(json)).hasStatus(400);
            verifyNoInteractions(watches);
        }

        @Test
        void deleteIs204() {
            assertThat(mvc.delete().uri("/watches/12").with(user(ana)).with(csrf())).hasStatus(204);
            verify(watches).delete(7, 12);
        }
    }
}
