package com.omiranimsath.lootdrop.alert;

/** A test alert was asked for, but the user has neither email alerts nor a Discord webhook. */
public class NoAlertChannelsException extends RuntimeException {

    public NoAlertChannelsException() {
        super("No alert channel is turned on");
    }
}
