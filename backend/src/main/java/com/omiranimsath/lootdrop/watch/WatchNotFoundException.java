package com.omiranimsath.lootdrop.watch;

/** No watch with that ID belongs to the signed-in user. Also used for other users' watches, so their IDs can't be probed. */
public class WatchNotFoundException extends RuntimeException {

    public WatchNotFoundException() {
        super("Watch not found");
    }
}
