package com.omiranimsath.lootdrop.account;

import java.io.Serial;
import java.util.List;
import java.util.Objects;
import org.springframework.security.core.userdetails.User;

/**
 * The account behind the current session, as Spring Security keeps it. It adds the account's
 * database ID to Spring's {@link User}, so controllers can load data by ID: the ID never
 * changes, unlike the email.
 *
 * <p>After a successful sign-in Spring Security erases the password hash from this object, so
 * the hash is never kept in the session.
 */
public class SignedInUser extends User {

    @Serial
    private static final long serialVersionUID = 1L;

    private final long userId;

    public SignedInUser(AppUser user) {
        super(user.getEmail(), user.getPasswordHash(), List.of());
        this.userId = Objects.requireNonNull(user.getId(), "the account must be saved first");
    }

    public long getUserId() {
        return userId;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof SignedInUser user && userId == user.userId && super.equals(other);
    }

    @Override
    public int hashCode() {
        return Long.hashCode(userId);
    }
}
