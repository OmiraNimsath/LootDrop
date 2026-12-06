package com.omiranimsath.lootdrop.price;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Price checking settings, bound from {@code lootdrop.prices}.
 *
 * @param checkInterval how long after a check the next one is due
 */
@ConfigurationProperties("lootdrop.prices")
public record PriceProperties(Duration checkInterval) {

    public PriceProperties {
        if (checkInterval == null || checkInterval.isNegative() || checkInterval.isZero()) {
            throw new IllegalArgumentException("lootdrop.prices.check-interval must be positive");
        }
    }
}
