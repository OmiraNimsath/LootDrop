package com.omiranimsath.lootdrop.game;

/** LootDrop has no saved game with this ID (its own ID, not the store's). */
public class UnknownGameException extends RuntimeException {

    public UnknownGameException(long gameId) {
        super("No saved game with ID " + gameId);
    }
}
