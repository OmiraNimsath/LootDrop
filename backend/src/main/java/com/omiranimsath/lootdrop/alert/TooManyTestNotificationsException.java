package com.omiranimsath.lootdrop.alert;

import java.time.Duration;

/** A test alert was asked for again too soon. */
public class TooManyTestNotificationsException extends RuntimeException {

    private final Duration retryAfter;

    public TooManyTestNotificationsException(Duration retryAfter) {
        super("Test notification asked for again too soon");
        this.retryAfter = retryAfter;
    }

    public Duration getRetryAfter() {
        return retryAfter;
    }
}
