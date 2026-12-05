package com.omiranimsath.lootdrop.store;

import org.jspecify.annotations.Nullable;

/**
 * The store could not answer: a network error, a timeout, an HTTP error status, or a response
 * we could not read. The cause keeps the original exception for logging.
 */
public class GameStoreUnavailableException extends RuntimeException {

    private final boolean retryable;

    /**
     * @param retryable true if trying again later may succeed (a timeout, HTTP 429 or 5xx);
     *                  false if it will not (HTTP 404, a response we cannot read)
     */
    public GameStoreUnavailableException(String message, @Nullable Throwable cause, boolean retryable) {
        super(message, cause);
        this.retryable = retryable;
    }

    public boolean isRetryable() {
        return retryable;
    }
}
