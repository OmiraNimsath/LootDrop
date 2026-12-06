package com.omiranimsath.lootdrop.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.omiranimsath.lootdrop.game.GameProperties;
import com.omiranimsath.lootdrop.support.TestEncryption;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

class AccountServiceTest {

    private static final String PASSWORD = "correct horse battery";

    private final AppUserRepository users = mock(AppUserRepository.class);
    private final PasswordEncoder passwordEncoder = PasswordEncoderFactories.createDelegatingPasswordEncoder();
    private AccountService service;

    @BeforeEach
    void setUp() {
        when(users.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        service = new AccountService(users, passwordEncoder, TestEncryption.encryptor(),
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

    @Nested
    class Settings {

        private static final String WEBHOOK = "https://discord.com/api/webhooks/123456789/secret-token_abc";

        private final AppUser ana = existingUser(7, "ana@example.com");

        @BeforeEach
        void setUp() {
            when(users.findById(7L)).thenReturn(Optional.of(ana));
        }

        @Test
        void changesOnlyTheFieldsGiven() {
            service.updateSettings(7, new SettingsChange(" Ana B ", "US", null, true, null));

            assertThat(ana.getDisplayName()).isEqualTo("Ana B");
            assertThat(ana.getCountryCode()).isEqualTo("US");
            assertThat(ana.isEmailAlerts()).isTrue(); // unchanged default
            assertThat(ana.isEpicAlerts()).isTrue();
            assertThat(ana.hasDiscordWebhook()).isFalse();
        }

        @Test
        void storesTheWebhookEncryptedAndReadsItBack() {
            service.updateSettings(7, webhook(WEBHOOK));

            assertThat(ana.getDiscordWebhookEncrypted()).startsWith("v1:").doesNotContain("secret-token");
            assertThat(service.discordWebhookUrl(7)).contains(WEBHOOK);
        }

        @Test
        void anEmptyWebhookRemovesIt() {
            service.updateSettings(7, webhook(WEBHOOK));

            service.updateSettings(7, webhook(""));

            assertThat(ana.hasDiscordWebhook()).isFalse();
            assertThat(service.discordWebhookUrl(7)).isEmpty();
        }

        @Test
        void aWebhookCopiedIntoAnotherAccountCannotBeRead() {
            service.updateSettings(7, webhook(WEBHOOK));
            AppUser ben = existingUser(8, "ben@example.com");
            ben.setDiscordWebhookEncrypted(ana.getDiscordWebhookEncrypted());
            when(users.findById(8L)).thenReturn(Optional.of(ben));

            assertThatIllegalStateException().isThrownBy(() -> service.discordWebhookUrl(8));
        }

        @Test
        void aMissingAccountIsReported() {
            assertThatThrownBy(() -> service.updateSettings(99, webhook("")))
                    .isInstanceOf(AccountNotFoundException.class);
        }

        private static SettingsChange webhook(String url) {
            return new SettingsChange(null, null, null, null, url);
        }
    }

    @Nested
    class DeleteAccount {

        private AppUser ana;

        @BeforeEach
        void setUp() {
            ana = service.register("ana@example.com", PASSWORD, "Ana");
            ReflectionTestUtils.setField(ana, "id", 7L);
            when(users.findById(7L)).thenReturn(Optional.of(ana));
        }

        @Test
        void theRightPasswordDeletesTheAccount() {
            assertThat(service.deleteAccount(7, PASSWORD)).isEqualTo("ana@example.com");

            verify(users).delete(ana);
        }

        @Test
        void aWrongPasswordDeletesNothing() {
            assertThatThrownBy(() -> service.deleteAccount(7, "wrong password here"))
                    .isInstanceOf(WrongPasswordException.class);

            verify(users, never()).delete(any());
        }
    }

    private static AppUser existingUser(long id, String email) {
        AppUser user = new AppUser(email, "{bcrypt}hash", "Ana", "LK", Instant.EPOCH);
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    private static DataIntegrityViolationException violation(String constraintName) {
        return new DataIntegrityViolationException("could not execute statement",
                new ConstraintViolationException("violation", new SQLException(), constraintName));
    }
}
