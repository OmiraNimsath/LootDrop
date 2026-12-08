package com.omiranimsath.lootdrop.watch.web;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import org.jspecify.annotations.Nullable;

/**
 * Body of {@code PATCH /api/watches/{id}}. Either part may be left out.
 *
 * @param rules  replaces all the rules when given (rules left out of it are turned off)
 * @param paused pauses (true) or resumes (false) alerts
 */
public record UpdateWatchRequest(
        @Nullable @Valid WatchRulesRequest rules,
        @Nullable Boolean paused) {

    @JsonIgnore
    @AssertTrue(message = "Give rules, paused or both")
    public boolean isAnythingGiven() {
        return rules != null || paused != null;
    }
}
