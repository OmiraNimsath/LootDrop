package com.omiranimsath.lootdrop.game.web;

import com.omiranimsath.lootdrop.game.GameLookupService;
import com.omiranimsath.lootdrop.game.GameProperties;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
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
    private final String country;

    GameController(GameLookupService lookup, GameProperties properties) {
        this.lookup = lookup;
        // Until users can choose their region in settings, every price is for the default region.
        this.country = properties.defaultCountry();
    }

    /** Preview a pasted store link or app ID with its current price. */
    @PostMapping("/resolve")
    GamePreviewResponse resolve(@Valid @RequestBody ResolveGameRequest request) {
        return GamePreviewResponse.from(lookup.preview(request.linkOrId(), country), country);
    }

    /** Search the store by name, for the search box. */
    @GetMapping("/search")
    SearchResponse search(@RequestParam @NotBlank @Size(min = 2, max = 100) String q) {
        return SearchResponse.from(lookup.search(q, country));
    }
}
