package com.omiranimsath.lootdrop.web;

import com.omiranimsath.lootdrop.account.AccountNotFoundException;
import com.omiranimsath.lootdrop.account.EmailAlreadyRegisteredException;
import com.omiranimsath.lootdrop.account.WrongPasswordException;
import com.omiranimsath.lootdrop.alert.NoAlertChannelsException;
import com.omiranimsath.lootdrop.alert.TooManyTestNotificationsException;
import com.omiranimsath.lootdrop.game.GameNotFoundException;
import com.omiranimsath.lootdrop.game.InvalidGameLinkException;
import com.omiranimsath.lootdrop.game.UnknownGameException;
import com.omiranimsath.lootdrop.security.TooManyLoginAttemptsException;
import com.omiranimsath.lootdrop.store.GameStoreUnavailableException;
import com.omiranimsath.lootdrop.watch.AlreadyWatchingException;
import com.omiranimsath.lootdrop.watch.NoPriceForTargetException;
import com.omiranimsath.lootdrop.watch.WatchLimitReachedException;
import com.omiranimsath.lootdrop.watch.WatchNotFoundException;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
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
 *
 * <p>Spring Security's rejections (401 and 403) are routed here too, by SecurityProblemHandler.
 * When several handlers match, Spring picks the most specific exception type, so a wrong password
 * gets BAD_CREDENTIALS, not the general UNAUTHENTICATED.
 */
@RestControllerAdvice
class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    /** Seconds a client should wait before retrying when a store is unavailable. */
    private static final String RETRY_AFTER_SECONDS = "30";

    /**
     * A request body that failed validation. Spring's own answer only says "Invalid request
     * content", so this adds which fields failed and why, for example
     * {@code "errors": [{ "field": "password", "message": "size must be between 10 and 72" }]},
     * so a form can show each message next to its field. Rejected values are never echoed: one
     * of them could be a password.
     */
    @Override
    protected @Nullable ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException e,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<Map<String, String>> errors = e.getBindingResult().getAllErrors().stream()
                .map(error -> Map.of(
                        "field", error instanceof FieldError field ? field.getField() : error.getObjectName(),
                        "message", Objects.requireNonNullElse(error.getDefaultMessage(), "is not valid")))
                .toList();
        String summary = errors.stream()
                .map(error -> error.get("field") + " " + error.get("message"))
                .sorted()
                .collect(Collectors.joining("; "));
        ProblemDetail body = problem(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Check these fields: " + summary + ".");
        body.setProperty("errors", errors);
        return handleExceptionInternal(e, body, headers, HttpStatus.BAD_REQUEST, request);
    }

    @ExceptionHandler(InvalidGameLinkException.class)
    ProblemDetail invalidGameLink(InvalidGameLinkException e) {
        return problem(HttpStatus.BAD_REQUEST, "INVALID_GAME_LINK",
                "Paste a Steam store link (https://store.steampowered.com/app/...) or a numeric app ID.");
    }

    @ExceptionHandler(GameNotFoundException.class)
    ProblemDetail gameNotFound(GameNotFoundException e) {
        return problem(HttpStatus.NOT_FOUND, "GAME_NOT_FOUND", "The store has no game with that ID.");
    }

    @ExceptionHandler(UnknownGameException.class)
    ProblemDetail unknownGame(UnknownGameException e) {
        return problem(HttpStatus.NOT_FOUND, "GAME_NOT_FOUND", "LootDrop has no game with that ID.");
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

    @ExceptionHandler(WatchNotFoundException.class)
    ProblemDetail watchNotFound(WatchNotFoundException e) {
        return problem(HttpStatus.NOT_FOUND, "WATCH_NOT_FOUND", "There is no watch with that ID in your watchlist.");
    }

    @ExceptionHandler(AlreadyWatchingException.class)
    ProblemDetail alreadyWatching(AlreadyWatchingException e) {
        return problem(HttpStatus.CONFLICT, "ALREADY_WATCHING", "This game is already in your watchlist.");
    }

    @ExceptionHandler(WatchLimitReachedException.class)
    ProblemDetail watchLimitReached(WatchLimitReachedException e) {
        return problem(HttpStatus.CONFLICT, "WATCH_LIMIT_REACHED",
                "You can watch up to " + e.getLimit() + " games. Remove one to add another.");
    }

    @ExceptionHandler(NoPriceForTargetException.class)
    ProblemDetail noPriceForTarget(NoPriceForTargetException e) {
        return problem(HttpStatus.UNPROCESSABLE_CONTENT, "NO_PRICE_FOR_TARGET",
                "This game has no price in your region yet, so a target price can't be set. Try a discount rule.");
    }

    @ExceptionHandler(NoAlertChannelsException.class)
    ProblemDetail noAlertChannels(NoAlertChannelsException e) {
        return problem(HttpStatus.UNPROCESSABLE_CONTENT, "NO_ALERT_CHANNELS",
                "Turn on email alerts or add a Discord webhook first, then send a test alert.");
    }

    @ExceptionHandler(TooManyTestNotificationsException.class)
    ResponseEntity<ProblemDetail> tooManyTestNotifications(TooManyTestNotificationsException e) {
        long seconds = Math.max(1, e.getRetryAfter().plusMillis(999).toSeconds());
        ProblemDetail body = problem(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_TEST_ALERTS",
                "A test alert was just sent. Try again in " + seconds + " seconds.");
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, Long.toString(seconds))
                .body(body);
    }

    @ExceptionHandler(EmailAlreadyRegisteredException.class)
    ProblemDetail emailTaken(EmailAlreadyRegisteredException e) {
        return problem(HttpStatus.CONFLICT, "EMAIL_TAKEN", "An account with this email already exists. Try signing in.");
    }

    @ExceptionHandler(WrongPasswordException.class)
    ProblemDetail wrongPassword(WrongPasswordException e) {
        // 403, not 401: the user is signed in, and a 401 would make the frontend think the session ended.
        return problem(HttpStatus.FORBIDDEN, "WRONG_PASSWORD", "The password is incorrect.");
    }

    @ExceptionHandler(AccountNotFoundException.class)
    ProblemDetail accountNotFound(AccountNotFoundException e) {
        return problem(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Sign in to continue.");
    }

    @ExceptionHandler(BadCredentialsException.class)
    ProblemDetail badCredentials(BadCredentialsException e) {
        // The same answer for an unknown email and a wrong password, so it doesn't reveal which emails have accounts.
        return problem(HttpStatus.UNAUTHORIZED, "BAD_CREDENTIALS", "The email or password is incorrect.");
    }

    @ExceptionHandler(TooManyLoginAttemptsException.class)
    ResponseEntity<ProblemDetail> tooManyLoginAttempts(TooManyLoginAttemptsException e) {
        // Round up, so a client that waits exactly this long is never still blocked.
        long seconds = Math.max(1, e.getRetryAfter().plusMillis(999).toSeconds());
        ProblemDetail body = problem(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_ATTEMPTS",
                "Too many failed sign-ins. Try again in " + Math.ceilDiv(seconds, 60) + " minute(s).");
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, Long.toString(seconds))
                .body(body);
    }

    @ExceptionHandler(AuthenticationException.class)
    ProblemDetail unauthenticated(AuthenticationException e) {
        return problem(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Sign in to continue.");
    }

    @ExceptionHandler(CsrfException.class)
    ProblemDetail csrfRejected(CsrfException e) {
        return problem(HttpStatus.FORBIDDEN, "CSRF_TOKEN_INVALID",
                "The request had no valid CSRF token. Reload the page and try again.");
    }

    @ExceptionHandler(AccessDeniedException.class)
    ProblemDetail accessDenied(AccessDeniedException e) {
        return problem(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "You are not allowed to do that.");
    }

    private static ProblemDetail problem(HttpStatus status, String code, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setProperty("code", code);
        return problem;
    }
}
