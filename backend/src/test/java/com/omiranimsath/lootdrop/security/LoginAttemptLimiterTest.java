package com.omiranimsath.lootdrop.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class LoginAttemptLimiterTest {

    private static final String IP = "203.0.113.7";
    private static final String OTHER_IP = "198.51.100.9";

    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-06T08:00:00Z"));
    private final LoginAttemptLimiter limiter =
            new LoginAttemptLimiter(new LoginRateLimitProperties(5, 20, Duration.ofMinutes(15)), clock);

    private void fail(String email, String ip, int times) {
        for (int i = 0; i < times; i++) {
            limiter.recordFailure(email, ip);
        }
    }

    @Test
    void allowsFourFailuresAndBlocksTheEmailAtTheFifth() {
        fail("ana@example.com", IP, 4);
        assertThatCode(() -> limiter.checkAllowed("ana@example.com", IP)).doesNotThrowAnyException();

        fail("ana@example.com", IP, 1);
        assertThatThrownBy(() -> limiter.checkAllowed("ana@example.com", IP))
                .isInstanceOf(TooManyLoginAttemptsException.class);
    }

    @Test
    void theEmailBlockAppliesFromAnyAddressAndInAnyLetterCase() {
        fail("ana@example.com", IP, 5);

        assertThatThrownBy(() -> limiter.checkAllowed(" ANA@Example.com", OTHER_IP))
                .isInstanceOf(TooManyLoginAttemptsException.class);
    }

    @Test
    void theBlockEndsFifteenMinutesAfterTheFirstFailure() {
        fail("ana@example.com", IP, 1);
        clock.advance(Duration.ofMinutes(10));
        fail("ana@example.com", IP, 4);

        assertThatThrownBy(() -> limiter.checkAllowed("ana@example.com", IP))
                .isInstanceOfSatisfying(TooManyLoginAttemptsException.class,
                        e -> assertThat(e.getRetryAfter()).isEqualTo(Duration.ofMinutes(5)));

        clock.advance(Duration.ofMinutes(5));
        assertThatCode(() -> limiter.checkAllowed("ana@example.com", IP)).doesNotThrowAnyException();
    }

    @Test
    void failuresAfterTheWindowStartANewCount() {
        fail("ana@example.com", IP, 4);
        clock.advance(Duration.ofMinutes(15));
        fail("ana@example.com", IP, 4);

        assertThatCode(() -> limiter.checkAllowed("ana@example.com", IP)).doesNotThrowAnyException();
    }

    @Test
    void aSuccessfulSignInClearsTheEmailCount() {
        fail("ana@example.com", IP, 4);

        limiter.recordSuccess("Ana@example.com");
        fail("ana@example.com", IP, 4);

        // 4 failures since the success, not 8.
        assertThatCode(() -> limiter.checkAllowed("ana@example.com", IP)).doesNotThrowAnyException();
    }

    @Test
    void aSuccessfulSignInDoesNotClearTheAddressCount() {
        for (int i = 0; i < 19; i++) {
            limiter.recordFailure("user" + i + "@example.com", IP);
        }

        // An attacker with one real account can't sign in to it to reset their address's count.
        limiter.recordSuccess("attacker@example.com");
        limiter.recordFailure("victim@example.com", IP);

        assertThatThrownBy(() -> limiter.checkAllowed("victim@example.com", IP))
                .isInstanceOf(TooManyLoginAttemptsException.class);
    }

    @Test
    void twentyFailuresFromOneAddressBlockEveryEmailFromIt() {
        for (int i = 0; i < 20; i++) {
            limiter.recordFailure("user" + i + "@example.com", IP);
        }

        assertThatThrownBy(() -> limiter.checkAllowed("someone.new@example.com", IP))
                .isInstanceOf(TooManyLoginAttemptsException.class);
        assertThatCode(() -> limiter.checkAllowed("someone.new@example.com", OTHER_IP)).doesNotThrowAnyException();
    }

    @Test
    void aMissingEmailCountsOnlyAgainstTheAddress() {
        fail(null, IP, 19);
        fail("", IP, 1);

        assertThatThrownBy(() -> limiter.checkAllowed(null, IP)).isInstanceOf(TooManyLoginAttemptsException.class);
        assertThatCode(() -> limiter.checkAllowed("ana@example.com", OTHER_IP)).doesNotThrowAnyException();
    }

    /** A clock the test can move forward, instead of waiting for real time to pass. */
    private static final class MutableClock extends Clock {

        private Instant now;

        MutableClock(Instant start) {
            this.now = start;
        }

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }
}
