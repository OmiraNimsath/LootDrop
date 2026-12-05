package com.omiranimsath.lootdrop.game;

/** What the user pasted is not a link or ID that any supported store recognises. */
public class InvalidGameLinkException extends RuntimeException {

    public InvalidGameLinkException() {
        super("Not a supported store link or game ID");
    }
}
