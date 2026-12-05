package com.omiranimsath.lootdrop.store;

import org.jspecify.annotations.Nullable;

/**
 * One result of searching a store by name.
 *
 * @param price null for free games or games without a price
 */
public record SearchHit(Store store, String storeGameId, String name, @Nullable String imageUrl, @Nullable Price price) {
}
