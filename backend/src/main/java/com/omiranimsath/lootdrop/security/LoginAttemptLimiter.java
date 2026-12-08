package com.omiranimsath.lootdrop.security;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.omiranimsath.lootdrop.account.AppUser;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * Counts failed sign-ins and blocks further attempts once there are too many.
 *
 * <ul>
 *   <li><b>Per email:</b> stops anyone guessing one account's password, even from many machines.
 *   <li><b>Per IP address:</b> stops one machine trying common passwords against many accounts.
 * </ul>
 *
 * Counting starts at the first failure and lasts one window (15 minutes by default). A block
 * applies even to the right password, otherwise an attacker would still learn when a guess was
 * right. The trade-off: someone who knows your email can block your sign-in for up to one window.
 *
 * <p>Counts live in this server's memory, capped in size so a flood of made-up emails can't use
 * it all up. With several servers each keeps its own counts, which is acceptable at this scale.
 */
public class LoginAttemptLimiter {

    /** Most emails and IP addresses tracked at once; the least recently used are dropped first. */
    private static final int MAX_TRACKED_KEYS = 100_000;

    private final LoginRateLimitProperties limits;
    private final Clock clock;
    private final Cache<String, Failures> failuresByEmail;
    private final Cache<String, Failures> failuresByIp;

    public LoginAttemptLimiter(LoginRateLimitProperties limits) {
        this(limits, Clock.systemUTC());
    }

    LoginAttemptLimiter(LoginRateLimitProperties limits, Clock clock) {
        this.limits = limits;
        this.clock = clock;
        // Entries are removed some time after their window ends, to free memory. Whether a
        // window is still open is decided below, from the clock, so tests can control time.
        this.failuresByEmail = newCache(limits.window());
        this.failuresByIp = newCache(limits.window());
    }

    private static Cache<String, Failures> newCache(Duration window) {
        return Caffeine.newBuilder().maximumSize(MAX_TRACKED_KEYS).expireAfterWrite(window).build();
    }

    /**
     * Throws if sign-in is blocked for this email or this IP address.
     *
     * @throws TooManyLoginAttemptsException with how long until the block ends
     */
    public void checkAllowed(@Nullable String email, String ip) {
        Instant now = clock.instant();
        Stream.of(
                        blockRemaining(failuresByEmail, emailKey(email), limits.maxFailuresPerEmail(), now),
                        blockRemaining(failuresByIp, ip, limits.maxFailuresPerIp(), now))
                .flatMap(Optional::stream)
                .max(Comparator.naturalOrder())
                .ifPresent(remaining -> {
                    throw new TooManyLoginAttemptsException(remaining);
                });
    }

    public void recordFailure(@Nullable String email, String ip) {
        Instant now = clock.instant();
        String key = emailKey(email);
        if (key != null) {
            count(failuresByEmail, key, now);
        }
        count(failuresByIp, ip, now);
    }

    /** A successful sign-in clears that email's failures. The IP count stays, so one success can't reset it. */
    public void recordSuccess(@Nullable String email) {
        String key = emailKey(email);
        if (key != null) {
            failuresByEmail.invalidate(key);
        }
    }

    private void count(Cache<String, Failures> cache, String key, Instant now) {
        cache.asMap().compute(key, (k, existing) ->
                existing == null || existing.hasEnded(now, limits.window()) ? new Failures(now) : existing)
                .count().incrementAndGet();
    }

    private Optional<Duration> blockRemaining(Cache<String, Failures> cache, @Nullable String key, int max, Instant now) {
        if (key == null) {
            return Optional.empty();
        }
        Failures failures = cache.getIfPresent(key);
        if (failures == null || failures.hasEnded(now, limits.window()) || failures.count().get() < max) {
            return Optional.empty();
        }
        return Optional.of(Duration.between(now, failures.windowStart().plus(limits.window())));
    }

    /** Case and surrounding spaces don't matter, so "Ana@x.com" and "ana@x.com " share a count. */
    private static @Nullable String emailKey(@Nullable String email) {
        return email == null || email.isBlank() ? null : AppUser.normalizeEmail(email);
    }

    private record Failures(Instant windowStart, AtomicInteger count) {

        Failures(Instant windowStart) {
            this(windowStart, new AtomicInteger());
        }

        boolean hasEnded(Instant now, Duration window) {
            return !now.isBefore(windowStart.plus(window));
        }
    }
}
