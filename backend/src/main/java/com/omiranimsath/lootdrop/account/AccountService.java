package com.omiranimsath.lootdrop.account;

import com.omiranimsath.lootdrop.game.GameProperties;
import com.omiranimsath.lootdrop.security.SecretEncryptor;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.Optional;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountService {

    private static final String EMAIL_UNIQUE_CONSTRAINT = "app_user_email_key";

    private final AppUserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final SecretEncryptor encryptor;
    private final String defaultCountry;

    public AccountService(AppUserRepository users, PasswordEncoder passwordEncoder, SecretEncryptor encryptor,
            GameProperties games) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.encryptor = encryptor;
        this.defaultCountry = games.defaultCountry();
    }

    /**
     * Creates an account. The password is hashed here and never stored or logged as given.
     *
     * @throws EmailAlreadyRegisteredException if the email (in any letter case) already has an account
     */
    @Transactional
    public AppUser register(String email, String password, String displayName) {
        String normalizedEmail = AppUser.normalizeEmail(email);
        if (users.existsByEmail(normalizedEmail)) {
            throw new EmailAlreadyRegisteredException();
        }
        // PostgreSQL keeps microseconds; truncating here means the time returned now equals the one read back later.
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        AppUser user = new AppUser(normalizedEmail, passwordEncoder.encode(password), displayName.strip(),
                defaultCountry, now);
        try {
            return users.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            // Two sign-ups with the same email at the same moment can both pass the check above.
            // The database's unique constraint stops the second one; report it the same way.
            if (violates(e, EMAIL_UNIQUE_CONSTRAINT)) {
                throw new EmailAlreadyRegisteredException();
            }
            throw e;
        }
    }

    @Transactional(readOnly = true)
    public Optional<AppUser> find(long userId) {
        return users.findById(userId);
    }

    /**
     * Applies the changed settings and leaves the rest as they are. The Discord webhook URL is
     * encrypted before it is stored.
     */
    @Transactional
    public AppUser updateSettings(long userId, SettingsChange change) {
        AppUser user = users.findById(userId).orElseThrow(AccountNotFoundException::new);
        if (change.displayName() != null) {
            user.changeDisplayName(change.displayName().strip());
        }
        if (change.countryCode() != null) {
            user.changeCountry(change.countryCode());
        }
        if (change.emailAlerts() != null) {
            user.setEmailAlerts(change.emailAlerts());
        }
        if (change.epicAlerts() != null) {
            user.setEpicAlerts(change.epicAlerts());
        }
        if (change.discordWebhookUrl() != null) {
            user.setDiscordWebhookEncrypted(change.discordWebhookUrl().isEmpty() ? null
                    : encryptor.encrypt(change.discordWebhookUrl(), webhookContext(userId)));
        }
        // No save() needed: JPA writes changes to a loaded entity when the transaction commits.
        return user;
    }

    /** The decrypted webhook URL, for sending notifications. Never return it to the browser. */
    @Transactional(readOnly = true)
    public Optional<String> discordWebhookUrl(long userId) {
        return users.findById(userId).flatMap(this::discordWebhookUrl);
    }

    /**
     * The decrypted webhook URL of an account already loaded. Not transactional, so a value that
     * fails to decrypt doesn't mark the caller's transaction for rollback.
     *
     * @throws IllegalStateException if the stored value can't be decrypted
     */
    public Optional<String> discordWebhookUrl(AppUser user) {
        String encrypted = user.getDiscordWebhookEncrypted();
        return encrypted == null ? Optional.empty()
                : Optional.of(encryptor.decrypt(encrypted, webhookContext(Objects.requireNonNull(user.getId()))));
    }

    /**
     * Deletes the account after checking its password, so a session left open on a shared
     * computer can't be used to delete it.
     *
     * @return the deleted account's email, which is also the name its sessions are stored under
     * @throws WrongPasswordException if the password doesn't match
     */
    @Transactional
    public String deleteAccount(long userId, String password) {
        AppUser user = users.findById(userId).orElseThrow(AccountNotFoundException::new);
        if (!passwordEncoder.matches(password, user.getPasswordHash())) {
            throw new WrongPasswordException();
        }
        users.delete(user);
        return user.getEmail();
    }

    /** Ties each encrypted webhook to its own account, so it can't be copied into another row. */
    private static String webhookContext(long userId) {
        return "app_user:" + userId + ":discord_webhook";
    }

    private static boolean violates(DataIntegrityViolationException e, String constraintName) {
        return e.getCause() instanceof ConstraintViolationException violation
                && constraintName.equals(violation.getConstraintName());
    }
}
