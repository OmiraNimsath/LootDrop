package com.omiranimsath.lootdrop.price;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Price checking settings, bound from {@code lootdrop.prices}.
 *
 * @param checkInterval      how long after a check the next one is due
 * @param claimLease         when the scheduler queues a tracker, it moves its next check this far
 *                           ahead, so it isn't queued twice. If the check is lost, the tracker is
 *                           due again when the lease runs out.
 * @param maxClaimsPerRun    the most trackers queued by one scheduler run
 * @param trackersPerMessage trackers per queue message; their prices are fetched in one batch
 * @param firstRetryDelay    after a failed check, the next try waits this long, doubling with each
 *                           further failure up to checkInterval
 * @param detailsMaxAge      a game's details (name, release status) are fetched again when older
 *                           than this; the brief allows at most once a day
 */
@ConfigurationProperties("lootdrop.prices")
public record PriceProperties(
        Duration checkInterval,
        Duration claimLease,
        int maxClaimsPerRun,
        int trackersPerMessage,
        Duration firstRetryDelay,
        Duration detailsMaxAge) {

    public PriceProperties {
        requirePositive(checkInterval, "check-interval");
        requirePositive(claimLease, "claim-lease");
        requirePositive(firstRetryDelay, "first-retry-delay");
        requirePositive(detailsMaxAge, "details-max-age");
        if (maxClaimsPerRun < 1 || trackersPerMessage < 1) {
            throw new IllegalArgumentException("lootdrop.prices.max-claims-per-run and trackers-per-message must be at least 1");
        }
    }

    /** The wait before the next try after {@code failures} failed checks in a row. */
    public Duration retryDelay(int failures) {
        Duration delay = firstRetryDelay.multipliedBy(1L << Math.min(Math.max(failures - 1, 0), 20));
        return delay.compareTo(checkInterval) > 0 ? checkInterval : delay;
    }

    private static void requirePositive(Duration value, String name) {
        if (value == null || value.isNegative() || value.isZero()) {
            throw new IllegalArgumentException("lootdrop.prices." + name + " must be positive");
        }
    }
}
