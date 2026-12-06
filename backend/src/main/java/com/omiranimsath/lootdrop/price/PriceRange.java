package com.omiranimsath.lootdrop.price;

import java.time.Duration;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** How far back a price history goes. */
public enum PriceRange {
    DAYS_30("30d", Duration.ofDays(30)),
    DAYS_90("90d", Duration.ofDays(90)),
    YEAR_1("1y", Duration.ofDays(365)),
    ALL("all", null);

    private final String label;
    private final @Nullable Duration length;

    PriceRange(String label, @Nullable Duration length) {
        this.label = label;
        this.length = length;
    }

    /** The value used in the API, for example "30d". */
    public String label() {
        return label;
    }

    /** @return when the range starts, or null for the whole history */
    public @Nullable Instant startBefore(Instant now) {
        return length == null ? null : now.minus(length);
    }

    /** @throws IllegalArgumentException for an unknown label */
    public static PriceRange fromLabel(String label) {
        for (PriceRange range : values()) {
            if (range.label.equals(label)) {
                return range;
            }
        }
        throw new IllegalArgumentException("Unknown price range: " + label);
    }
}
