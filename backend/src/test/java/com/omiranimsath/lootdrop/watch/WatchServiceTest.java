package com.omiranimsath.lootdrop.watch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.omiranimsath.lootdrop.account.AppUser;
import com.omiranimsath.lootdrop.game.Game;
import com.omiranimsath.lootdrop.game.GameCatalog;
import com.omiranimsath.lootdrop.game.GameRepository;
import com.omiranimsath.lootdrop.price.PriceProperties;
import com.omiranimsath.lootdrop.price.PriceSnapshot;
import com.omiranimsath.lootdrop.price.PriceSnapshotRepository;
import com.omiranimsath.lootdrop.price.PriceTracker;
import com.omiranimsath.lootdrop.price.PriceTracker.Status;
import com.omiranimsath.lootdrop.price.PriceTrackerRepository;
import com.omiranimsath.lootdrop.price.PriceTrackingService;
import com.omiranimsath.lootdrop.store.GameDetails;
import com.omiranimsath.lootdrop.store.Price;
import com.omiranimsath.lootdrop.store.Store;
import com.omiranimsath.lootdrop.support.PostgresTestConfiguration;
import com.omiranimsath.lootdrop.support.TestGames;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.test.context.TestPropertySource;

/** The watchlist against real PostgreSQL. Each test runs in a transaction that is rolled back. */
@DataJpaTest
@Import({PostgresTestConfiguration.class, WatchServiceTest.Config.class})
@TestPropertySource(properties = {"lootdrop.watches.max-per-user=3", "lootdrop.prices.check-interval=6h"})
class WatchServiceTest {

    @TestConfiguration
    @EnableConfigurationProperties({WatchProperties.class, PriceProperties.class})
    @Import({WatchService.class, GameCatalog.class, PriceTrackingService.class})
    static class Config {
    }

    private static final WatchRules ANY_DISCOUNT = new WatchRules(true, null, null, false, false);
    private static final Price ON_SALE = new Price("USD", 5999, 2999, 50);

    @Autowired
    private WatchService service;

    @Autowired
    private WatchRepository watches;

    @Autowired
    private GameRepository games;

    @Autowired
    private PriceTrackerRepository trackers;

    @Autowired
    private PriceSnapshotRepository snapshots;

    @Autowired
    private TestEntityManager entityManager;

    private long ana;
    private long ben;

    @BeforeEach
    void createUsers() {
        ana = user("ana@example.com");
        ben = user("ben@example.com");
    }

    private long user(String email) {
        AppUser user = entityManager.persist(new AppUser(email, "{bcrypt}hash", "Tester", "LK", Instant.EPOCH));
        return Objects.requireNonNull(user.getId());
    }

    private static GameDetails withPrice(GameDetails game, @Nullable Price price) {
        return new GameDetails(game.store(), game.storeGameId(), game.name(), game.type(), game.headerImageUrl(),
                game.storeUrl(), game.free(), game.comingSoon(), game.releaseDateText(), price);
    }

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }

    private Game savedGame(GameDetails details) {
        return games.findByStoreAndStoreGameId(details.store(), details.storeGameId()).orElseThrow();
    }

    private PriceTracker trackerOf(GameDetails details) {
        return trackers.findByGameAndCountryCode(savedGame(details), "LK").orElseThrow();
    }

    private List<PriceSnapshot> historyOf(GameDetails details) {
        return snapshots.findByGameAndCountryCodeOrderByRecordedAtAsc(savedGame(details), "LK");
    }

    @Nested
    class Create {

        @Test
        void theFirstWatchSavesTheGameStartsTrackingAndRecordsTheFirstPrice() {
            Instant before = Instant.now();

            Watch watch = service.create(ana, TestGames.ELDEN_RING, "LK", ANY_DISCOUNT);
            flushAndClear();

            assertThat(savedGame(TestGames.ELDEN_RING).getName()).isEqualTo("ELDEN RING");
            PriceTracker tracker = trackerOf(TestGames.ELDEN_RING);
            assertThat(tracker.getId()).isEqualTo(watch.getTracker().getId());
            assertThat(tracker.getStatus()).isEqualTo(Status.ACTIVE);
            assertThat(tracker.getLastPrice()).isEqualTo(TestGames.ELDEN_RING.price());
            assertThat(tracker.getLastCheckedAt()).isAfterOrEqualTo(before.minusMillis(1));
            // The price was just read, so the next check is one interval later.
            assertThat(tracker.getNextCheckAt()).isEqualTo(tracker.getLastCheckedAt().plus(Duration.ofHours(6)));
            assertThat(historyOf(TestGames.ELDEN_RING)).singleElement()
                    .satisfies(point -> assertThat(point.getPrice()).isEqualTo(TestGames.ELDEN_RING.price()));
        }

        @Test
        void usersWatchingTheSameGameShareOneTracker() {
            Watch first = service.create(ana, TestGames.ELDEN_RING, "LK", ANY_DISCOUNT);
            Watch second = service.create(ben, TestGames.ELDEN_RING, "LK", ANY_DISCOUNT);
            flushAndClear();

            assertThat(second.getTracker().getId()).isEqualTo(first.getTracker().getId());
            assertThat(games.count()).isEqualTo(1);
            // The price hadn't changed, so there is still one point in the history.
            assertThat(historyOf(TestGames.ELDEN_RING)).hasSize(1);
        }

        @Test
        void aChangedPriceSeenWhenAddingAddsAHistoryPoint() {
            service.create(ana, TestGames.ELDEN_RING, "LK", ANY_DISCOUNT);
            service.create(ben, withPrice(TestGames.ELDEN_RING, ON_SALE), "LK", ANY_DISCOUNT);
            flushAndClear();

            assertThat(historyOf(TestGames.ELDEN_RING)).extracting(PriceSnapshot::getPrice)
                    .containsExactly(TestGames.ELDEN_RING.price(), ON_SALE);
            assertThat(trackerOf(TestGames.ELDEN_RING).getLastPrice()).isEqualTo(ON_SALE);
        }

        @Test
        void aGameWithoutAPriceIsTrackedAsUnavailable() {
            service.create(ana, TestGames.COUNTER_STRIKE_2, "LK", new WatchRules(false, null, null, false, true));
            flushAndClear();

            assertThat(trackerOf(TestGames.COUNTER_STRIKE_2).getLastPrice()).isNull();
            assertThat(historyOf(TestGames.COUNTER_STRIKE_2)).singleElement()
                    .satisfies(point -> assertThat(point.isAvailable()).isFalse());
        }

        @Test
        void theSameGameCanOnlyBeWatchedOnce() {
            service.create(ana, TestGames.ELDEN_RING, "LK", ANY_DISCOUNT);

            assertThatThrownBy(() -> service.create(ana, TestGames.ELDEN_RING, "LK", ANY_DISCOUNT))
                    .isInstanceOf(AlreadyWatchingException.class);
        }

        @Test
        void aUserCanWatchUpToTheLimit() {
            service.create(ana, TestGames.ELDEN_RING, "LK", ANY_DISCOUNT);
            service.create(ana, TestGames.COUNTER_STRIKE_2, "LK", ANY_DISCOUNT);
            service.create(ana, game("3"), "LK", ANY_DISCOUNT);

            assertThatThrownBy(() -> service.create(ana, game("4"), "LK", ANY_DISCOUNT))
                    .isInstanceOfSatisfying(WatchLimitReachedException.class, e -> assertThat(e.getLimit()).isEqualTo(3));
            // Another user has their own limit.
            service.create(ben, game("4"), "LK", ANY_DISCOUNT);
        }

        @Test
        void aTargetPriceIsInTheCurrencyTheGameIsSoldIn() {
            Watch watch = service.create(ana, TestGames.ELDEN_RING, "LK", new WatchRules(false, null, 2999L, false, false));

            assertThat(watch.getTargetCurrency()).isEqualTo("USD");
            assertThat(watch.getRules().targetPriceMinor()).isEqualTo(2999L);
        }

        @Test
        void aTargetPriceNeedsAPriceToCompareWith() {
            assertThatThrownBy(() -> service.create(ana, TestGames.COUNTER_STRIKE_2, "LK",
                    new WatchRules(false, null, 0L, false, false)))
                    .isInstanceOf(NoPriceForTargetException.class);
        }

        private static GameDetails game(String appId) {
            return new GameDetails(Store.STEAM, appId, "Game " + appId, "game", null,
                    "https://store.steampowered.com/app/" + appId + "/", false, false, null, ON_SALE);
        }
    }

    @Nested
    class Ownership {

        @Test
        void anotherUsersWatchIsNotFound() {
            long watchId = Objects.requireNonNull(service.create(ana, TestGames.ELDEN_RING, "LK", ANY_DISCOUNT).getId());

            assertThatThrownBy(() -> service.find(ben, watchId)).isInstanceOf(WatchNotFoundException.class);
            assertThatThrownBy(() -> service.update(ben, watchId, null, true)).isInstanceOf(WatchNotFoundException.class);
            assertThatThrownBy(() -> service.delete(ben, watchId)).isInstanceOf(WatchNotFoundException.class);
            assertThat(service.find(ana, watchId).isPaused()).isFalse();
        }
    }

    @Nested
    class Update {

        @Test
        void replacesTheRulesAndPauses() {
            long id = Objects.requireNonNull(service.create(ana, TestGames.ELDEN_RING, "LK", ANY_DISCOUNT).getId());

            service.update(ana, id, new WatchRules(false, 40, 1999L, false, false), true);
            flushAndClear();

            Watch found = service.find(ana, id);
            assertThat(found.getRules()).isEqualTo(new WatchRules(false, 40, 1999L, false, false));
            assertThat(found.getTargetCurrency()).isEqualTo("USD");
            assertThat(found.isPaused()).isTrue();
        }

        @Test
        void leavesTheRulesAloneWhenOnlyPausing() {
            long id = Objects.requireNonNull(service.create(ana, TestGames.ELDEN_RING, "LK",
                    new WatchRules(false, 30, null, false, false)).getId());

            service.update(ana, id, null, true);
            service.update(ana, id, null, false);
            flushAndClear();

            assertThat(service.find(ana, id).getRules().minDiscountPercent()).isEqualTo(30);
        }
    }

    @Nested
    class Delete {

        @Test
        void removingTheLastWatchIdlesTheTrackerButKeepsTheHistory() {
            long id = Objects.requireNonNull(service.create(ana, TestGames.ELDEN_RING, "LK", ANY_DISCOUNT).getId());

            service.delete(ana, id);
            flushAndClear();

            assertThat(watches.count()).isZero();
            assertThat(trackerOf(TestGames.ELDEN_RING).getStatus()).isEqualTo(Status.IDLE);
            assertThat(historyOf(TestGames.ELDEN_RING)).hasSize(1);
        }

        @Test
        void theTrackerKeepsRunningWhileSomeoneElseWatches() {
            long anas = Objects.requireNonNull(service.create(ana, TestGames.ELDEN_RING, "LK", ANY_DISCOUNT).getId());
            service.create(ben, TestGames.ELDEN_RING, "LK", ANY_DISCOUNT);

            service.delete(ana, anas);
            flushAndClear();

            assertThat(trackerOf(TestGames.ELDEN_RING).getStatus()).isEqualTo(Status.ACTIVE);
        }

        @Test
        void watchingAgainWakesAnIdleTracker() {
            long id = Objects.requireNonNull(service.create(ana, TestGames.ELDEN_RING, "LK", ANY_DISCOUNT).getId());
            service.delete(ana, id);
            flushAndClear();

            service.create(ben, withPrice(TestGames.ELDEN_RING, ON_SALE), "LK", ANY_DISCOUNT);
            flushAndClear();

            assertThat(trackerOf(TestGames.ELDEN_RING).getStatus()).isEqualTo(Status.ACTIVE);
            assertThat(historyOf(TestGames.ELDEN_RING)).extracting(PriceSnapshot::getPrice)
                    .containsExactly(TestGames.ELDEN_RING.price(), ON_SALE);
        }

        @Test
        void deletingAnAccountDeletesItsWatches() {
            service.create(ana, TestGames.ELDEN_RING, "LK", ANY_DISCOUNT);
            service.create(ben, TestGames.ELDEN_RING, "LK", ANY_DISCOUNT);
            flushAndClear();

            entityManager.getEntityManager().createNativeQuery("DELETE FROM app_user WHERE id = :id")
                    .setParameter("id", ana).executeUpdate();

            assertThat(watches.findAll()).extracting(Watch::getUserId).containsExactly(ben);
        }
    }

    @Nested
    class List_ {

        @Test
        void newestFirstOrBiggestDiscountFirstWithUnpricedGamesLast() {
            service.create(ana, TestGames.COUNTER_STRIKE_2, "LK", new WatchRules(false, null, null, false, true));
            service.create(ana, withPrice(TestGames.ELDEN_RING, ON_SALE), "LK", ANY_DISCOUNT);
            service.create(ana, TestGames.withAppId(TestGames.ELDEN_RING, "99", new Price("USD", 1000, 1000, 0)),
                    "LK", ANY_DISCOUNT);
            service.create(ben, TestGames.withAppId(TestGames.ELDEN_RING, "98", ON_SALE), "LK", ANY_DISCOUNT);
            flushAndClear();

            assertThat(names(service.list(ana, WatchSort.NEWEST, 0, 10)))
                    .containsExactly("ELDEN RING 99", "ELDEN RING", "Counter-Strike 2");
            assertThat(names(service.list(ana, WatchSort.BIGGEST_DISCOUNT, 0, 10)))
                    .containsExactly("ELDEN RING", "ELDEN RING 99", "Counter-Strike 2");
        }

        @Test
        void pagesCountOnlyTheUsersOwnWatches() {
            service.create(ana, TestGames.ELDEN_RING, "LK", ANY_DISCOUNT);
            service.create(ana, TestGames.COUNTER_STRIKE_2, "LK", ANY_DISCOUNT);
            service.create(ben, TestGames.ELDEN_RING, "LK", ANY_DISCOUNT);
            flushAndClear();

            Page<Watch> second = service.list(ana, WatchSort.NEWEST, 1, 1);

            assertThat(second.getTotalElements()).isEqualTo(2);
            assertThat(second.getTotalPages()).isEqualTo(2);
            assertThat(names(second)).containsExactly("ELDEN RING");
        }

        @Test
        void listsOneGamesWatchesOfTheUserOnly() {
            Watch elden = service.create(ana, TestGames.ELDEN_RING, "LK", ANY_DISCOUNT);
            service.create(ana, TestGames.COUNTER_STRIKE_2, "LK", ANY_DISCOUNT);
            service.create(ben, TestGames.ELDEN_RING, "LK", ANY_DISCOUNT);
            long gameId = elden.getTracker().getGame().getId();
            flushAndClear();

            Page<Watch> page = service.list(ana, gameId, WatchSort.NEWEST, 0, 10);

            assertThat(page.getTotalElements()).isEqualTo(1);
            assertThat(page.getContent()).extracting(Watch::getId).containsExactly(elden.getId());
            assertThat(service.list(ben, gameId, WatchSort.NEWEST, 0, 10).getContent())
                    .extracting(Watch::getId).doesNotContain(elden.getId());
        }

        private static List<String> names(Page<Watch> page) {
            return page.map(watch -> watch.getTracker().getGame().getName()).getContent();
        }
    }

    @Nested
    class DatabaseRules {

        @Test
        void theDatabaseRefusesAWatchWithoutRules() {
            service.create(ana, TestGames.ELDEN_RING, "LK", ANY_DISCOUNT);
            flushAndClear();

            assertThatThrownBy(() -> entityManager.getEntityManager().createNativeQuery(
                            "UPDATE watch SET any_discount = false").executeUpdate())
                    .hasStackTraceContaining("watch_has_rule_check");
        }

        @Test
        void theDatabaseRefusesATargetWithoutACurrency() {
            service.create(ana, TestGames.ELDEN_RING, "LK", ANY_DISCOUNT);
            flushAndClear();

            assertThatThrownBy(() -> entityManager.getEntityManager().createNativeQuery(
                            "UPDATE watch SET target_price_minor = 100").executeUpdate())
                    .hasStackTraceContaining("watch_target_price_check");
        }
    }
}
