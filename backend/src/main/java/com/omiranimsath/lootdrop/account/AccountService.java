package com.omiranimsath.lootdrop.account;

import com.omiranimsath.lootdrop.game.GameProperties;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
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
    private final String defaultCountry;

    public AccountService(AppUserRepository users, PasswordEncoder passwordEncoder, GameProperties games) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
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

    private static boolean violates(DataIntegrityViolationException e, String constraintName) {
        return e.getCause() instanceof ConstraintViolationException violation
                && constraintName.equals(violation.getConstraintName());
    }
}
