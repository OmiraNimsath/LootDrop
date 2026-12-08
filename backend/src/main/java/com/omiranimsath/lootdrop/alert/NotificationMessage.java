package com.omiranimsath.lootdrop.alert;

/** The body of a notifications queue message: only the ID; the row holds the rest. */
public record NotificationMessage(long notificationId) {
}
