package com.omiranimsath.lootdrop.account.web;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.omiranimsath.lootdrop.account.SettingsChange;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Locale;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Body of {@code PATCH /api/me}. Every field is optional: a missing (or null) field is left as it is.
 *
 * @param countryCode       the region for prices, ISO 3166 (for example "LK"); letter case doesn't matter
 * @param discordWebhookUrl a Discord webhook URL, or an empty string to remove it. Only
 *                          {@code https://discord.com/api/webhooks/<id>/<token>} is accepted, so the
 *                          server never sends alerts anywhere else.
 */
public record UpdateSettingsRequest(
        @Nullable @Size(max = 50) @Pattern(regexp = ".*\\S.*", message = "must not be blank") String displayName,
        @Nullable String countryCode,
        @Nullable Boolean emailAlerts,
        @Nullable Boolean epicAlerts,
        @Nullable @Pattern(regexp = "^$|^https://discord\\.com/api/webhooks/\\d{1,20}/[A-Za-z0-9_-]{1,100}$",
                message = "must be a https://discord.com/api/webhooks/... URL") String discordWebhookUrl) {

    private static final Set<String> COUNTRIES = Set.of(Locale.getISOCountries());

    public UpdateSettingsRequest {
        countryCode = countryCode == null ? null : countryCode.strip().toUpperCase(Locale.ROOT);
        discordWebhookUrl = discordWebhookUrl == null ? null : discordWebhookUrl.strip();
    }

    @JsonIgnore
    @AssertTrue(message = "countryCode must be an ISO 3166 country code, for example LK")
    public boolean isCountryCodeKnown() {
        return countryCode == null || COUNTRIES.contains(countryCode);
    }

    SettingsChange toChange() {
        return new SettingsChange(displayName, countryCode, emailAlerts, epicAlerts, discordWebhookUrl);
    }

    /** Hides the webhook URL, which works like a password, if the request is ever logged. */
    @Override
    public String toString() {
        return "UpdateSettingsRequest[displayName=" + displayName + ", countryCode=" + countryCode
                + ", emailAlerts=" + emailAlerts + ", epicAlerts=" + epicAlerts
                + ", discordWebhookUrl=" + (discordWebhookUrl == null ? null : "(hidden)") + "]";
    }
}
