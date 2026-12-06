package com.omiranimsath.lootdrop.watch;

/** A target price was asked for on a game that has no price in the user's region yet. */
public class NoPriceForTargetException extends RuntimeException {

    public NoPriceForTargetException() {
        super("The game has no price to set a target against");
    }
}
