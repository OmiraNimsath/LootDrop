package com.omiranimsath.lootdrop.watch.web;

import com.omiranimsath.lootdrop.game.web.ResolveGameRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/**
 * Body of {@code POST /api/watches}, for example
 * {@code { "game": { "url": "https://store.steampowered.com/app/1245620/" }, "rules": { "anyDiscount": true } }}.
 *
 * @param game  the game, given the same way as for a preview: a store link or an app ID
 * @param rules when to send an alert
 */
public record CreateWatchRequest(
        @NotNull @Valid ResolveGameRequest game,
        @NotNull @Valid WatchRulesRequest rules) {
}
