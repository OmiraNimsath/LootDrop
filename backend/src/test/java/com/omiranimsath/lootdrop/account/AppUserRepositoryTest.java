package com.omiranimsath.lootdrop.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.omiranimsath.lootdrop.support.PostgresTestConfiguration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;

@DataJpaTest
@Import(PostgresTestConfiguration.class)
class AppUserRepositoryTest {

    private static final Instant CREATED = Instant.parse("2026-12-06T08:00:00Z");
    private static final String HASH = "{bcrypt}$2a$10$abcdefghijklmnopqrstuuJ8s0F9kq3sQyJ1u2v3w4x5y6z7A8B9C";

    @Autowired
    private AppUserRepository users;

    @Autowired
    private TestEntityManager entityManager;

    @Test
    void savesAnAccountAndFindsItByEmail() {
        users.save(new AppUser("Ana@Example.com", HASH, "Ana", "LK", CREATED));
        entityManager.flush();
        entityManager.clear();

        AppUser found = users.findByEmail("ana@example.com").orElseThrow();

        assertThat(found.getId()).isNotNull();
        assertThat(found.getPasswordHash()).isEqualTo(HASH);
        assertThat(found.getDisplayName()).isEqualTo("Ana");
        assertThat(found.isEmailAlerts()).isTrue();
        assertThat(found.isEpicAlerts()).isFalse();
        assertThat(found.getCreatedAt()).isEqualTo(CREATED);
        assertThat(users.existsByEmail("ana@example.com")).isTrue();
        assertThat(users.existsByEmail("someone@example.com")).isFalse();
    }

    @Test
    void anEmailCanOnlyBelongToOneAccount() {
        users.saveAndFlush(new AppUser("ana@example.com", HASH, "Ana", "LK", CREATED));
        AppUser sameEmailOtherCase = new AppUser("ANA@example.com", HASH, "Ana again", "LK", CREATED);

        assertThatThrownBy(() -> users.saveAndFlush(sameEmailOtherCase))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("app_user_email_key");
    }

    @Test
    void theDatabaseRejectsAnEmailWithCapitals() {
        // The entity always lower-cases emails, so write the row with plain SQL to test the database's own rule.
        var insert = entityManager.getEntityManager().createNativeQuery("""
                INSERT INTO app_user (email, password_hash, display_name, country_code, email_alerts, epic_alerts, created_at)
                VALUES ('Ana@example.com', 'x', 'Ana', 'LK', true, false, now())""");

        assertThatThrownBy(insert::executeUpdate).hasMessageContaining("app_user_email_check");
    }
}
