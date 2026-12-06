package com.omiranimsath.lootdrop.game.web;

import com.omiranimsath.lootdrop.account.RegionResolver;
import com.omiranimsath.lootdrop.account.SignedInUser;
import com.omiranimsath.lootdrop.game.GameLookupService;
import com.omiranimsath.lootdrop.price.PriceHistoryService;
import com.omiranimsath.lootdrop.price.PriceRange;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Locale;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Game lookups for the "add a game" flow. Nothing here is saved: these endpoints only show what
 * a game is and what it costs, so the user can decide whether to watch it.
 */
@RestController
@RequestMapping("/games")
class GameController {

    private final GameLookupService lookup;
    private final RegionResolver regions;
    private final PriceHistoryService history;

    GameController(GameLookupService lookup, RegionResolver regions, PriceHistoryService history) {
        this.lookup = lookup;
        this.regions = regions;
        this.history = history;
    }

    /** Preview a pasted store link or app ID with its current price. */
    @PostMapping("/resolve")
    GamePreviewResponse resolve(@Valid @RequestBody ResolveGameRequest request,
            @AuthenticationPrincipal @Nullable SignedInUser user) {
        String country = regions.regionFor(user);
        return GamePreviewResponse.from(lookup.preview(request.linkOrId(), country), country);
    }

    /** Search the store by name, for the search box. */
    @GetMapping("/search")
    SearchResponse search(@RequestParam @NotBlank @Size(min = 2, max = 100) String q,
            @AuthenticationPrincipal @Nullable SignedInUser user) {
        return SearchResponse.from(lookup.search(q, regions.regionFor(user)));
    }

    /**
     * A saved game's price history, for the chart on its page.
     *
     * @param id      LootDrop's ID for the game (from a watch), not the store's
     * @param country the region; defaults to the user's region, or LK for visitors
     * @param range   30d, 90d (default), 1y or all
     */
    @GetMapping("/{id}/prices")
    PriceHistoryResponse prices(@PathVariable long id,
            @RequestParam(required = false) @Nullable @Pattern(regexp = "[A-Za-z]{2}") String country,
            @RequestParam(defaultValue = "90d") @Pattern(regexp = "30d|90d|1y|all") String range,
            @AuthenticationPrincipal @Nullable SignedInUser user) {
        String countryCode = country != null ? country.toUpperCase(Locale.ROOT) : regions.regionFor(user);
        PriceRange priceRange = PriceRange.fromLabel(range);
        return PriceHistoryResponse.from(history.history(id, countryCode, priceRange), priceRange);
    }
}
