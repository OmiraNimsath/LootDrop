package com.omiranimsath.lootdrop.account;

import org.jspecify.annotations.Nullable;

/**
 * Changes to a user's settings. A null field means "leave it as it is".
 *
 * @param countryCode       two upper-case letters, already validated
 * @param discordWebhookUrl a validated Discord webhook URL; an empty string removes the webhook
 */
public record SettingsChange(
        @Nullable String displayName,
        @Nullable String countryCode,
        @Nullable Boolean emailAlerts,
        @Nullable Boolean epicAlerts,
        @Nullable String discordWebhookUrl) {
}
