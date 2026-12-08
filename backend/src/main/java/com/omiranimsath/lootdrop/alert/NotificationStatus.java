package com.omiranimsath.lootdrop.alert;

public enum NotificationStatus {
    /** Waiting to be sent, or to be tried again. */
    PENDING,
    SENT,
    /** Given up: a permanent error, or too many failed tries. */
    FAILED
}
