package com.omiranimsath.lootdrop.watch;

import static org.assertj.core.api.Assertions.assertThat;

import com.omiranimsath.lootdrop.game.Game;
import com.omiranimsath.lootdrop.price.PriceTracker;
import com.omiranimsath.lootdrop.store.GameDetails;
import com.omiranimsath.lootdrop.store.Price;
import com.omiranimsath.lootdrop.support.TestGames;
import java.time.Instant;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/** Alert rules fire on transitions: once when a condition starts to hold, again only after it stopped. */
class WatchTest {

    private static final Instant NOW = Instant.parse("2026-12-06T10:00:00Z");
    private static final Price FULL = new Price("USD", 5999, 5999, 0);
    private static final Price HALF_OFF = new Price("USD", 5999, 2999, 50);
    private static final Price THIRD_OFF = new Price("USD", 5999, 3999, 33);
    private static final Price FREE = new Price("USD", 5999, 0, 100);

    private static final WatchRules ANY_DISCOUNT = new WatchRules(true, null, null, false, false);

    private static Watch watch(WatchRules rules, @Nullable String targetCurrency, @Nullable Price price,
            boolean comingSoon) {
        var details = TestGames.ELDEN_RING;
        var game = new Game(new GameDetails(details.store(), details.storeGameId(),
                details.name(), details.type(), details.headerImageUrl(), details.storeUrl(), false, comingSoon,
                details.releaseDateText(), price), NOW);
        var tracker = new PriceTracker(game, "LK", NOW);
        tracker.recordCheck(price, NOW, NOW);
        return new Watch(1, tracker, rules, targetCurrency, NOW);
    }

    private static Watch watch(WatchRules rules, @Nullable Price price) {
        return watch(rules, null, price, false);
    }

    private static MarketState state(@Nullable Price price) {
        return new MarketState(price, false, false);
    }

    @Nested
    class Discount {

        @Test
        void firesOnceWhenASaleStartsAndNotAgainWhileItLasts() {
            Watch watch = watch(ANY_DISCOUNT, FULL);

            assertThat(watch.evaluate(state(HALF_OFF))).contains(WatchAlert.DISCOUNT_STARTED);
            assertThat(watch.evaluate(state(HALF_OFF))).isEmpty();
            assertThat(watch.evaluate(state(THIRD_OFF))).isEmpty(); // a different sale price, the same sale
        }

        @Test
        void reArmsWhenTheSaleEnds() {
            Watch watch = watch(ANY_DISCOUNT, FULL);
            watch.evaluate(state(HALF_OFF));

            assertThat(watch.evaluate(state(FULL))).isEmpty();
            assertThat(watch.evaluate(state(HALF_OFF))).contains(WatchAlert.DISCOUNT_STARTED);
        }

        @Test
        void aSaleAlreadyOnWhenTheWatchIsCreatedDoesNotAlert() {
            Watch watch = watch(ANY_DISCOUNT, HALF_OFF);

            assertThat(watch.isDealActive(state(HALF_OFF))).isTrue();
            assertThat(watch.evaluate(state(HALF_OFF))).isEmpty();
        }

        @Test
        void aMinimumDiscountIgnoresSmallerSales() {
            Watch watch = watch(new WatchRules(false, 40, null, false, false), FULL);

            assertThat(watch.evaluate(state(THIRD_OFF))).isEmpty();
            assertThat(watch.evaluate(state(HALF_OFF))).contains(WatchAlert.DISCOUNT_STARTED);
        }

        @Test
        void noPriceIsNotASale() {
            Watch watch = watch(ANY_DISCOUNT, FULL);

            assertThat(watch.evaluate(state(null))).isEmpty();
        }
    }

    @Nested
    class TargetPrice {

        private final WatchRules target3000 = new WatchRules(false, null, 3000L, false, false);

        @Test
        void firesWhenThePriceDropsToTheTarget() {
            Watch watch = watch(target3000, "USD", FULL, false);

            assertThat(watch.evaluate(state(THIRD_OFF))).isEmpty(); // 39.99 is still above 30.00
            assertThat(watch.evaluate(state(HALF_OFF))).contains(WatchAlert.TARGET_REACHED);
            assertThat(watch.evaluate(state(HALF_OFF))).isEmpty();
        }

        @Test
        void aPriceInAnotherCurrencyNeverMeetsIt() {
            Watch watch = watch(target3000, "USD", FULL, false);

            assertThat(watch.evaluate(state(new Price("EUR", 5999, 1000, 83)))).isEmpty();
        }
    }

    @Nested
    class ReleaseAndFreeToKeep {

        @Test
        void releaseFiresWhenAComingSoonGameComesOut() {
            Watch watch = watch(new WatchRules(false, null, null, true, false), null, null, true);

            assertThat(watch.evaluate(new MarketState(null, false, true))).isEmpty();
            assertThat(watch.evaluate(new MarketState(FULL, false, false))).contains(WatchAlert.RELEASED);
            assertThat(watch.evaluate(new MarketState(FULL, false, false))).isEmpty();
        }

        @Test
        void freeToKeepFiresForAPaidGameAtZero() {
            Watch watch = watch(new WatchRules(false, null, null, false, true), FULL);

            assertThat(watch.evaluate(state(FREE))).contains(WatchAlert.FREE_TO_KEEP);
        }

        @Test
        void aFreeToPlayGameIsNeverFreeToKeep() {
            Watch watch = watch(new WatchRules(false, null, null, false, true), FULL);

            assertThat(watch.evaluate(new MarketState(new Price("USD", 0, 0, 0), true, false))).isEmpty();
        }
    }

    @Test
    void sendsOneAlertWhenSeveralRulesStartToHoldAtOnce() {
        Watch watch = watch(new WatchRules(true, null, 3000L, false, true), "USD", FULL, false);

        // 100% off meets free-to-keep, the target and the discount rule; only the first counts.
        assertThat(watch.evaluate(state(FREE))).contains(WatchAlert.FREE_TO_KEEP);
        // The outranked rules were disarmed too, so they don't follow up one check later.
        assertThat(watch.evaluate(state(FREE))).isEmpty();
        assertThat(watch.evaluate(state(HALF_OFF))).isEmpty(); // still a discount and under target
    }

    @Test
    void aPausedWatchSendsNothingAndDoesNotCatchUpWhenResumed() {
        Watch watch = watch(ANY_DISCOUNT, FULL);
        watch.setPaused(true);

        assertThat(watch.evaluate(state(HALF_OFF))).isEmpty();
        watch.setPaused(false);
        assertThat(watch.evaluate(state(HALF_OFF))).isEmpty();
        // The next sale alerts as usual.
        watch.evaluate(state(FULL));
        assertThat(watch.evaluate(state(HALF_OFF))).contains(WatchAlert.DISCOUNT_STARTED);
    }

    @Test
    void changedRulesAreArmedAgainstTheCurrentState() {
        Watch watch = watch(new WatchRules(false, 60, null, false, false), FULL);

        // 50% off is below the 60% minimum, so nothing yet.
        assertThat(watch.evaluate(state(HALF_OFF))).isEmpty();
        // Lowering the minimum while the sale is on doesn't alert for it, like a new watch.
        watch.changeRules(new WatchRules(false, 40, null, false, false), null, state(HALF_OFF));
        assertThat(watch.evaluate(state(HALF_OFF))).isEmpty();
    }
}
