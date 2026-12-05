package com.omiranimsath.lootdrop.store;

/**
 * The result of checking one game's price. A sealed interface lists every possible outcome,
 * so a {@code switch} over it must handle all three, and the compiler checks that it does.
 */
public sealed interface PriceLookup {

    /** The game is for sale at this price. */
    record Priced(Price price) implements PriceLookup {
    }

    /** The game exists but has no price: it is free, or not on sale yet. */
    record Unpriced() implements PriceLookup {
    }

    /** The store has no game with this ID (or no longer lists it). */
    record NotFound() implements PriceLookup {
    }
}
