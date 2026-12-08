package com.omiranimsath.lootdrop.watch.web;

import com.omiranimsath.lootdrop.account.RegionResolver;
import com.omiranimsath.lootdrop.account.SignedInUser;
import com.omiranimsath.lootdrop.game.GameLookupService;
import com.omiranimsath.lootdrop.store.GameDetails;
import com.omiranimsath.lootdrop.watch.Watch;
import com.omiranimsath.lootdrop.watch.WatchService;
import com.omiranimsath.lootdrop.watch.WatchSort;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import java.util.Locale;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * The signed-in user's watchlist. Every endpoint needs sign-in (SecurityConfig), and a user can
 * only see and change their own watches: another user's watch ID gets 404, as if it didn't exist.
 */
@RestController
@RequestMapping("/watches")
class WatchController {

    private final WatchService watches;
    private final GameLookupService lookup;
    private final RegionResolver regions;

    WatchController(WatchService watches, GameLookupService lookup, RegionResolver regions) {
        this.watches = watches;
        this.lookup = lookup;
        this.regions = regions;
    }

    /** Adds a game to the watchlist, priced in the user's region. */
    @PostMapping
    ResponseEntity<WatchResponse> create(@AuthenticationPrincipal SignedInUser user,
            @Valid @RequestBody CreateWatchRequest request, UriComponentsBuilder uri) {
        String country = regions.regionFor(user);
        // The store call happens here, before the service opens a database transaction.
        GameDetails details = lookup.preview(request.game().linkOrId(), country);
        Watch watch = watches.create(user.getUserId(), details, country, request.rules().toRules());
        return ResponseEntity.created(uri.path("/watches/{id}").buildAndExpand(watch.getId()).toUri())
                .body(WatchResponse.from(watch));
    }

    /**
     * One page of the watchlist.
     *
     * @param sort   "newest" (default) or "discount" (biggest discount first)
     * @param gameId only the watches of this game (LootDrop's game ID), newest first; the game page
     *               uses it to find the watch behind a "/games/{id}" link
     */
    @GetMapping
    WatchPageResponse list(@AuthenticationPrincipal SignedInUser user,
            @RequestParam(defaultValue = "0") @Min(0) @Max(1_000) int page,
            @RequestParam(defaultValue = "24") @Min(1) @Max(100) int size,
            @RequestParam(defaultValue = "newest") @Pattern(regexp = "newest|discount") String sort,
            @RequestParam(required = false) @Nullable @Positive Long gameId) {
        WatchSort order = sort.equals("discount") ? WatchSort.BIGGEST_DISCOUNT : WatchSort.NEWEST;
        return WatchPageResponse.from(gameId == null
                ? watches.list(user.getUserId(), order, page, size)
                : watches.list(user.getUserId(), gameId, order, page, size));
    }

    @GetMapping("/{id}")
    WatchResponse get(@AuthenticationPrincipal SignedInUser user, @PathVariable long id) {
        return WatchResponse.from(watches.find(user.getUserId(), id));
    }

    /** Changes the rules, or pauses or resumes alerts. */
    @PatchMapping("/{id}")
    WatchResponse update(@AuthenticationPrincipal SignedInUser user, @PathVariable long id,
            @Valid @RequestBody UpdateWatchRequest request) {
        return WatchResponse.from(watches.update(user.getUserId(), id,
                request.rules() == null ? null : request.rules().toRules(), request.paused()));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@AuthenticationPrincipal SignedInUser user, @PathVariable long id) {
        watches.delete(user.getUserId(), id);
    }
}
