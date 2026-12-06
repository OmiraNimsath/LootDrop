package com.omiranimsath.lootdrop.account;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

/** A LootDrop account. The password is only ever stored as a one-way hash. */
@Entity
@Table(name = "app_user")
public class AppUser {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private @Nullable Long id;

    private String email;

    private String passwordHash;

    private String displayName;

    private String countryCode;

    private boolean emailAlerts;

    private boolean epicAlerts;

    /** Encrypted by SecretEncryptor; null if not set. */
    @Column(name = "discord_webhook_enc")
    private @Nullable String discordWebhookEncrypted;

    @Column(updatable = false)
    private Instant createdAt;

    protected AppUser() {
    }

    /**
     * A new account with email alerts on and Epic free-game alerts off.
     *
     * @param passwordHash the output of a {@code PasswordEncoder}, never the password itself
     * @param countryCode  two upper-case letters, for example "LK"
     */
    public AppUser(String email, String passwordHash, String displayName, String countryCode, Instant createdAt) {
        this.email = normalizeEmail(email);
        this.passwordHash = passwordHash;
        this.displayName = displayName;
        this.countryCode = countryCode;
        this.emailAlerts = true;
        this.epicAlerts = false;
        this.createdAt = createdAt;
    }

    /**
     * The form emails are stored and looked up in: trimmed and lower-cased. Strictly, the part
     * before the @ may be case-sensitive, but no common mail provider treats it that way, and
     * people often type their address with different capitals.
     */
    public static String normalizeEmail(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    public void changeDisplayName(String displayName) {
        this.displayName = displayName;
    }

    /** @param countryCode two upper-case letters, for example "LK" */
    public void changeCountry(String countryCode) {
        this.countryCode = countryCode;
    }

    public void setEmailAlerts(boolean emailAlerts) {
        this.emailAlerts = emailAlerts;
    }

    public void setEpicAlerts(boolean epicAlerts) {
        this.epicAlerts = epicAlerts;
    }

    /** @param encrypted the output of SecretEncryptor, or null to remove the webhook */
    public void setDiscordWebhookEncrypted(@Nullable String encrypted) {
        this.discordWebhookEncrypted = encrypted;
    }

    /** Null until the account is saved. */
    public @Nullable Long getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getCountryCode() {
        return countryCode;
    }

    public boolean isEmailAlerts() {
        return emailAlerts;
    }

    public boolean isEpicAlerts() {
        return epicAlerts;
    }

    public @Nullable String getDiscordWebhookEncrypted() {
        return discordWebhookEncrypted;
    }

    public boolean hasDiscordWebhook() {
        return discordWebhookEncrypted != null;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
