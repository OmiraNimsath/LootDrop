package com.omiranimsath.lootdrop.web;

import com.omiranimsath.lootdrop.game.GameNotFoundException;
import com.omiranimsath.lootdrop.game.InvalidGameLinkException;
import com.omiranimsath.lootdrop.store.GameStoreUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Turns exceptions into RFC 9457 "problem details" JSON responses, for example:
 *
 * <pre>
 * { "type": "about:blank", "title": "Not Found", "status": 404,
 *   "detail": "Steam has no game with that ID.", "code": "GAME_NOT_FOUND" }
 * </pre>
 *
 * Extending {@link ResponseEntityExceptionHandler} gives Spring's own errors (invalid JSON,
 * failed validation, missing parameters) the same format. The extra {@code code} field is a
 * stable value the frontend can check, unlike the human-readable {@code detail}.
 */
@RestControllerAdvice
class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    /** Seconds a client should wait before retrying when a store is unavailable. */
    private static final String RETRY_AFTER_SECONDS = "30";

    @ExceptionHandler(InvalidGameLinkException.class)
    ProblemDetail invalidGameLink(InvalidGameLinkException e) {
        return problem(HttpStatus.BAD_REQUEST, "INVALID_GAME_LINK",
                "Paste a Steam store link (https://store.steampowered.com/app/...) or a numeric app ID.");
    }

    @ExceptionHandler(GameNotFoundException.class)
    ProblemDetail gameNotFound(GameNotFoundException e) {
        return problem(HttpStatus.NOT_FOUND, "GAME_NOT_FOUND", "The store has no game with that ID.");
    }

    @ExceptionHandler(GameStoreUnavailableException.class)
    ResponseEntity<ProblemDetail> storeUnavailable(GameStoreUnavailableException e) {
        log.warn("Store unavailable: {}", e.getMessage());
        ProblemDetail body = problem(HttpStatus.SERVICE_UNAVAILABLE, "STORE_UNAVAILABLE",
                "The store is not responding right now. Please try again in a moment.");
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .header(HttpHeaders.RETRY_AFTER, RETRY_AFTER_SECONDS)
                .body(body);
    }

    private static ProblemDetail problem(HttpStatus status, String code, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setProperty("code", code);
        return problem;
    }
}
