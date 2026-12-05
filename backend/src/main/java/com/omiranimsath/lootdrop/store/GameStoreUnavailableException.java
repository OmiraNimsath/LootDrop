package com.omiranimsath.lootdrop.store;

/**
 * The store could not answer: a network error, a timeout, an HTTP error status, or a response
 * we could not read. The cause keeps the original exception for logging and retry decisions.
 */
public class GameStoreUnavailableException extends RuntimeException {

    public GameStoreUnavailableException(String message) {
        super(message);
    }

    public GameStoreUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
