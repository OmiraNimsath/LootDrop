package com.omiranimsath.lootdrop.watch;

/** The user already has the most watches allowed. Each watch costs store requests, so there is a cap. */
public class WatchLimitReachedException extends RuntimeException {

    private final int limit;

    public WatchLimitReachedException(int limit) {
        super("Watch limit of " + limit + " reached");
        this.limit = limit;
    }

    public int getLimit() {
        return limit;
    }
}
