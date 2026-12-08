package com.omiranimsath.lootdrop.watch;

import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNoException;

import org.junit.jupiter.api.Test;

class WatchRulesTest {

    @Test
    void eachRuleOnItsOwnIsEnough() {
        assertThatNoException().isThrownBy(() -> {
            new WatchRules(true, null, null, false, false);
            new WatchRules(false, 1, null, false, false);
            new WatchRules(false, 100, null, false, false);
            new WatchRules(false, null, 0L, false, false);
            new WatchRules(false, null, null, true, false);
            new WatchRules(false, null, null, false, true);
        });
    }

    @Test
    void aWatchNeedsAtLeastOneRule() {
        assertThatIllegalArgumentException().isThrownBy(() -> new WatchRules(false, null, null, false, false));
    }

    @Test
    void anyDiscountAndAMinimumDiscountContradictEachOther() {
        assertThatIllegalArgumentException().isThrownBy(() -> new WatchRules(true, 20, null, false, false));
    }

    @Test
    void valuesOutOfRangeAreRejected() {
        assertThatIllegalArgumentException().isThrownBy(() -> new WatchRules(false, 0, null, false, false));
        assertThatIllegalArgumentException().isThrownBy(() -> new WatchRules(false, 101, null, false, false));
        assertThatIllegalArgumentException().isThrownBy(() -> new WatchRules(false, null, -1L, false, false));
    }
}
