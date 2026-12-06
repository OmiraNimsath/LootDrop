package com.omiranimsath.lootdrop.game.web;

import com.omiranimsath.lootdrop.account.RegionResolver;
import com.omiranimsath.lootdrop.account.SignedInUser;
import com.omiranimsath.lootdrop.game.GameLookupService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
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

    GameController(GameLookupService lookup, RegionResolver regions) {
        this.lookup = lookup;
        this.regions = regions;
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
}
