package com.omiranimsath.lootdrop.store.steam;

import com.omiranimsath.lootdrop.store.GameStoreUnavailableException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.core.IntervalFunction;
import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.ratelimiter.RateLimiterConfig;
import io.github.resilience4j.ratelimiter.RequestNotPermitted;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Wraps every Steam request in three Resilience4j layers, from the outside in:
 *
 * <pre>
 * retry  →  circuit breaker  →  rate limiter  →  the HTTP request
 * </pre>
 *
 * <ul>
 *   <li><b>Rate limiter</b> (innermost): at most one request per period, shared by the whole
 *       process. Retries are requests too, so each attempt waits for its own turn.</li>
 *   <li><b>Circuit breaker</b>: if at least half of the last 10 attempts failed, stop calling
 *       Steam for a while and fail fast instead of piling on.</li>
 *   <li><b>Retry</b> (outermost): try again only when a retry can help (timeouts, HTTP 429
 *       and 5xx), waiting longer each time with random jitter so callers don't retry in step.
 *       An open circuit or a full rate-limit queue is never retried.</li>
 * </ul>
 */
final class SteamCallGuard {

    private static final Logger log = LoggerFactory.getLogger(SteamCallGuard.class);

    private final RateLimiter rateLimiter;
    private final CircuitBreaker circuitBreaker;
    private final Retry retry;

    SteamCallGuard(SteamProperties properties) {
        var rateLimit = properties.rateLimit();
        this.rateLimiter = RateLimiter.of("steam", RateLimiterConfig.custom()
                .limitForPeriod(1)
                .limitRefreshPeriod(rateLimit.period())
                .timeoutDuration(rateLimit.maxWait())
                .build());

        var breaker = properties.circuitBreaker();
        this.circuitBreaker = CircuitBreaker.of("steam", CircuitBreakerConfig.custom()
                .slidingWindowType(CircuitBreakerConfig.SlidingWindowType.COUNT_BASED)
                .slidingWindowSize(10)
                .minimumNumberOfCalls(5)
                .failureRateThreshold(breaker.failureRateThreshold())
                .waitDurationInOpenState(breaker.openDuration())
                .permittedNumberOfCallsInHalfOpenState(2)
                // Only outages count as failures. A 404 or odd JSON means Steam answered.
                .recordException(SteamCallGuard::isRetryable)
                .build());

        var retrySettings = properties.retry();
        this.retry = Retry.of("steam", RetryConfig.custom()
                .maxAttempts(retrySettings.maxAttempts())
                // initialBackoff, then x2 each time; each wait is randomised by +/-50% (jitter).
                .intervalFunction(IntervalFunction.ofExponentialRandomBackoff(retrySettings.initialBackoff(), 2.0, 0.5))
                .retryOnException(SteamCallGuard::isRetryable)
                .build());

        retry.getEventPublisher().onRetry(event -> log.warn("Retrying Steam request (attempt {}) in {}: {}",
                event.getNumberOfRetryAttempts() + 1, event.getWaitInterval(), event.getLastThrowable().getMessage()));
        circuitBreaker.getEventPublisher().onStateTransition(event -> log.warn("Steam circuit breaker: {}",
                event.getStateTransition()));
    }

    <T> T call(Supplier<T> request) {
        Supplier<T> limited = RateLimiter.decorateSupplier(rateLimiter, request);
        Supplier<T> guarded = CircuitBreaker.decorateSupplier(circuitBreaker, limited);
        Supplier<T> retried = Retry.decorateSupplier(retry, guarded);
        try {
            return retried.get();
        } catch (CallNotPermittedException e) {
            throw new GameStoreUnavailableException(
                    "Steam is failing, so requests are paused for a while (circuit breaker open)", e, false);
        } catch (RequestNotPermitted e) {
            throw new GameStoreUnavailableException(
                    "Too many Steam requests are waiting; try again shortly (rate limit)", e, false);
        }
    }

    CircuitBreaker.State circuitState() {
        return circuitBreaker.getState();
    }

    private static boolean isRetryable(Throwable error) {
        return error instanceof GameStoreUnavailableException e && e.isRetryable();
    }
}
