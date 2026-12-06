package com.omiranimsath.lootdrop.alert;

/** Sending an alert failed. */
public class DeliveryException extends RuntimeException {

    private final boolean permanent;

    /** @param permanent true if trying again can't help */
    public DeliveryException(String message, boolean permanent, Throwable cause) {
        super(message, cause);
        this.permanent = permanent;
    }

    public DeliveryException(String message, boolean permanent) {
        super(message);
        this.permanent = permanent;
    }

    public boolean isPermanent() {
        return permanent;
    }
}
