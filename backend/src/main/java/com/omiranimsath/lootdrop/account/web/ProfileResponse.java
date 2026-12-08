package com.omiranimsath.lootdrop.account.web;

import com.omiranimsath.lootdrop.account.AppUser;
import java.time.Instant;

/**
 * The signed-in user's own account, as {@code GET /api/me} returns it. Never includes the
 * password hash, and only says whether a Discord webhook is set, never the URL itself.
 */
public record ProfileResponse(
        String email,
        String displayName,
        String countryCode,
        boolean emailAlerts,
        boolean epicAlerts,
        boolean discordWebhookConfigured,
        Instant createdAt) {

    static ProfileResponse from(AppUser user) {
        return new ProfileResponse(user.getEmail(), user.getDisplayName(), user.getCountryCode(),
                user.isEmailAlerts(), user.isEpicAlerts(), user.hasDiscordWebhook(), user.getCreatedAt());
    }
}
