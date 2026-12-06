package com.omiranimsath.lootdrop.account;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Emails passed in must already be normalized with {@link AppUser#normalizeEmail}. */
public interface AppUserRepository extends JpaRepository<AppUser, Long> {

    Optional<AppUser> findByEmail(String email);

    boolean existsByEmail(String email);
}
