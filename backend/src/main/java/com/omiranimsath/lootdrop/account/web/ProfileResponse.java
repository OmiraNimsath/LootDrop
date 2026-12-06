package com.omiranimsath.lootdrop.account.web;

import com.omiranimsath.lootdrop.account.AppUser;
import java.time.Instant;

/** The signed-in user's own account, as {@code GET /api/me} returns it. Never includes the password hash. */
public record ProfileResponse(
        String email,
        String displayName,
        String countryCode,
        boolean emailAlerts,
        boolean epicAlerts,
        Instant createdAt) {

    static ProfileResponse from(AppUser user) {
        return new ProfileResponse(user.getEmail(), user.getDisplayName(), user.getCountryCode(),
                user.isEmailAlerts(), user.isEpicAlerts(), user.getCreatedAt());
    }
}
