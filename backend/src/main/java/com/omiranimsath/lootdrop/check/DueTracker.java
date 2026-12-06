package com.omiranimsath.lootdrop.check;

/** A tracker the scheduler has claimed for checking. */
public record DueTracker(long trackerId, String countryCode) {
}
