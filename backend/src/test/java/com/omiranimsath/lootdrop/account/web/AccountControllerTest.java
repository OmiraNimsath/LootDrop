package com.omiranimsath.lootdrop.account.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import com.omiranimsath.lootdrop.account.AccountService;
import com.omiranimsath.lootdrop.account.AppUser;
import com.omiranimsath.lootdrop.account.EmailAlreadyRegisteredException;
import com.omiranimsath.lootdrop.account.SignedInUser;
import com.omiranimsath.lootdrop.security.SecurityConfig;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** The web layer with the real security rules. The service is a mock. */
@WebMvcTest(AccountController.class)
@Import(SecurityConfig.class)
class AccountControllerTest {

    private static final String PASSWORD = "correct horse battery";

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private AccountService accounts;

    private static AppUser savedUser(long id) {
        AppUser user = new AppUser("ana@example.com", "{bcrypt}hash", "Ana", "LK",
                Instant.parse("2026-12-06T08:00:00Z"));
        ReflectionTestUtils.setField(user, "id", id); // normally set by the database
        return user;
    }

    @Nested
    class Register {

        private MvcTestResult register(String json) {
            return mvc.post().uri("/auth/register").with(csrf())
                    .contentType(MediaType.APPLICATION_JSON).content(json).exchange();
        }

        @Test
        void returns201WithTheNewProfile() {
            when(accounts.register("Ana@example.com", PASSWORD, "Ana")).thenReturn(savedUser(7));

            assertThat(register("""
                    { "email": "Ana@example.com", "password": "%s", "displayName": "Ana" }""".formatted(PASSWORD)))
                    .hasStatus(201)
                    .bodyJson().isLenientlyEqualTo("""
                            { "email": "ana@example.com", "displayName": "Ana", "countryCode": "LK",
                              "emailAlerts": true, "epicAlerts": false, "createdAt": "2026-12-06T08:00:00Z" }""");
        }

        @ParameterizedTest
        @ValueSource(strings = {
                "{ \"email\": \"not-an-email\", \"password\": \"correct horse battery\", \"displayName\": \"Ana\" }",
                "{ \"email\": \"ana@example.com\", \"password\": \"too short\", \"displayName\": \"Ana\" }",
                "{ \"email\": \"ana@example.com\", \"password\": \"correct horse battery\", \"displayName\": \" \" }",
                "{ \"email\": \"ana@example.com\", \"displayName\": \"Ana\" }",
                // 30 characters, but 90 bytes: too long for BCrypt.
                "{ \"email\": \"ana@example.com\", \"password\": \"€€€€€€€€€€€€€€€€€€€€€€€€€€€€€€\", \"displayName\": \"Ana\" }"
        })
        void rejectsInvalidInput(String json) {
            assertThat(register(json)).hasStatus(400).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
            verifyNoInteractions(accounts);
        }

        @Test
        void aTakenEmailIs409WithCode() {
            when(accounts.register(anyString(), anyString(), anyString())).thenThrow(new EmailAlreadyRegisteredException());

            assertThat(register("""
                    { "email": "ana@example.com", "password": "%s", "displayName": "Ana" }""".formatted(PASSWORD)))
                    .hasStatus(409)
                    .bodyJson().extractingPath("$.code").isEqualTo("EMAIL_TAKEN");
        }

        @Test
        void withoutACsrfTokenIs403() {
            assertThat(mvc.post().uri("/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                    { "email": "ana@example.com", "password": "%s", "displayName": "Ana" }""".formatted(PASSWORD)))
                    .hasStatus(403)
                    .bodyJson().extractingPath("$.code").isEqualTo("CSRF_TOKEN_INVALID");
            verifyNoInteractions(accounts);
        }
    }

    @Nested
    class Me {

        @Test
        void needsSignIn() {
            assertThat(mvc.get().uri("/me"))
                    .hasStatus(401)
                    .hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
                    .bodyJson().extractingPath("$.code").isEqualTo("UNAUTHENTICATED");
        }

        @Test
        void returnsTheSignedInUsersProfile() {
            AppUser ana = savedUser(7);
            when(accounts.find(7)).thenReturn(Optional.of(ana));

            assertThat(mvc.get().uri("/me").with(user(new SignedInUser(ana))))
                    .hasStatusOk()
                    .bodyJson().extractingPath("$.email").isEqualTo("ana@example.com");
        }

        @Test
        void anAccountDeletedDuringTheSessionIs401() {
            AppUser ana = savedUser(7);
            when(accounts.find(7)).thenReturn(Optional.empty());

            assertThat(mvc.get().uri("/me").with(user(new SignedInUser(ana))))
                    .hasStatus(401)
                    .bodyJson().extractingPath("$.code").isEqualTo("UNAUTHENTICATED");
        }
    }
}
