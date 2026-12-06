package com.omiranimsath.lootdrop.game.web;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

/**
 * Body of {@code POST /api/games/resolve}: either a store link or a numeric app ID.
 *
 * @param url   a store link (or an ID typed as text), for example "https://store.steampowered.com/app/1245620/"
 * @param appId a numeric Steam app ID, for example 1245620
 */
public record ResolveGameRequest(
        @Nullable @Size(max = 2048) String url,
        @Nullable @Positive Long appId) {

    @JsonIgnore
    @AssertTrue(message = "Give exactly one of url or appId")
    public boolean isExactlyOneGiven() {
        boolean hasUrl = url != null && !url.isBlank();
        return hasUrl != (appId != null);
    }

    /** The value to resolve, whichever field was given. Call only after validation. */
    public String linkOrId() {
        return appId != null ? appId.toString() : url;
    }
}
