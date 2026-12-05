package com.omiranimsath.lootdrop.game;

import com.omiranimsath.lootdrop.store.Store;

/** The link was valid, but the store has no game with that ID. */
public class GameNotFoundException extends RuntimeException {

    public GameNotFoundException(Store store, String gameId) {
        super(store + " has no game with ID " + gameId);
    }
}
