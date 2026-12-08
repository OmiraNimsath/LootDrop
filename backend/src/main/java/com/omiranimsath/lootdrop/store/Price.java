package com.omiranimsath.lootdrop.store;

import jakarta.persistence.Embeddable;
import java.util.Objects;

/**
 * A price as the store reports it, in the currency's <em>minor units</em> (cents for USD).
 * Money is never stored as a floating-point number, because 0.1 + 0.2 != 0.3 in binary.
 *
 * <p>{@code @Embeddable} lets an entity keep a Price as four of its own columns. When all four
 * are null, JPA reads the whole Price as null, which means "the store showed no price".
 *
 * @param currency        ISO 4217 code, for example "USD"
 * @param initialMinor    the normal price before any discount
 * @param finalMinor      the price the buyer pays now
 * @param discountPercent 0 to 100, as reported by the store
 */
@Embeddable
public record Price(String currency, long initialMinor, long finalMinor, int discountPercent) {

    public Price {
        Objects.requireNonNull(currency, "currency");
        if (initialMinor < 0 || finalMinor < 0) {
            throw new IllegalArgumentException("Prices cannot be negative");
        }
        if (discountPercent < 0 || discountPercent > 100) {
            throw new IllegalArgumentException("discountPercent must be between 0 and 100");
        }
    }

    public boolean isDiscounted() {
        return discountPercent > 0;
    }
}
