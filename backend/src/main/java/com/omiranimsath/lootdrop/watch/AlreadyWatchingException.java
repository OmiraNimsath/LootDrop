package com.omiranimsath.lootdrop.watch;

/** The user already watches this game in this region. */
public class AlreadyWatchingException extends RuntimeException {

    public AlreadyWatchingException() {
        super("Already watching this game");
    }
}
