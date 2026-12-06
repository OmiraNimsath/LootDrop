package com.omiranimsath.lootdrop.watch;

/** The alerts a watch can fire, in priority order: one check sends at most one, the first that fired. */
public enum WatchAlert {
    /** A paid game became free to keep (100% off). */
    FREE_TO_KEEP,
    /** A "coming soon" game was released. */
    RELEASED,
    /** The price dropped to the target or below. */
    TARGET_REACHED,
    /** The discount reached the rule's minimum (any discount, or at least X%). */
    DISCOUNT_STARTED
}
