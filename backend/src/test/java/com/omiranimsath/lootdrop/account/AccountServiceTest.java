package com.omiranimsath.lootdrop.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.omiranimsath.lootdrop.game.GameProperties;
import java.sql.SQLException;
import java.time.Duration;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;

class AccountServiceTest {

    private static final String PASSWORD = "correct horse battery";

    private final AppUserRepository users = mock(AppUserRepository.class);
    private final PasswordEncoder passwordEncoder = PasswordEncoderFactories.createDelegatingPasswordEncoder();
    private AccountService service;

    @BeforeEach
    void setUp() {
        when(users.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        service = new AccountService(users, passwordEncoder,
                new GameProperties("LK", Duration.ofMinutes(10), Duration.ofHours(1)));
    }

    @Test
    void storesANormalizedEmailAndAHashedPassword() {
        AppUser user = service.register("  Ana@Example.COM ", PASSWORD, "  Ana ");

        assertThat(user.getEmail()).isEqualTo("ana@example.com");
        assertThat(user.getDisplayName()).isEqualTo("Ana");
        assertThat(user.getCountryCode()).isEqualTo("LK");
        assertThat(user.getPasswordHash()).startsWith("{bcrypt}").doesNotContain(PASSWORD);
        assertThat(passwordEncoder.matches(PASSWORD, user.getPasswordHash())).isTrue();
    }

    @Test
    void theCreationTimeIsWholeMicrosecondsLikePostgresStoresIt() {
        AppUser user = service.register("ana@example.com", PASSWORD, "Ana");

        assertThat(user.getCreatedAt().getNano() % 1_000).isZero();
    }

    @Test
    void theSamePasswordGetsADifferentHashEachTime() {
        // BCrypt adds a random salt, so equal passwords can't be spotted in the table.
        String first = service.register("a@example.com", PASSWORD, "A").getPasswordHash();
        String second = service.register("b@example.com", PASSWORD, "B").getPasswordHash();

        assertThat(first).isNotEqualTo(second);
    }

    @Test
    void aRegisteredEmailIsRejectedBeforeSaving() {
        when(users.existsByEmail("ana@example.com")).thenReturn(true);

        assertThatThrownBy(() -> service.register("ANA@example.com", PASSWORD, "Ana"))
                .isInstanceOf(EmailAlreadyRegisteredException.class);
        verify(users, never()).saveAndFlush(any());
    }

    @Test
    void aSimultaneousSignUpCaughtByTheDatabaseIsReportedTheSameWay() {
        when(users.saveAndFlush(any())).thenThrow(violation("app_user_email_key"));

        assertThatThrownBy(() -> service.register("ana@example.com", PASSWORD, "Ana"))
                .isInstanceOf(EmailAlreadyRegisteredException.class);
    }

    @Test
    void otherDatabaseErrorsAreNotDisguisedAsADuplicateEmail() {
        DataIntegrityViolationException other = violation("app_user_country_code_check");
        when(users.saveAndFlush(any())).thenThrow(other);

        assertThatThrownBy(() -> service.register("ana@example.com", PASSWORD, "Ana")).isSameAs(other);
    }

    private static DataIntegrityViolationException violation(String constraintName) {
        return new DataIntegrityViolationException("could not execute statement",
                new ConstraintViolationException("violation", new SQLException(), constraintName));
    }
}
