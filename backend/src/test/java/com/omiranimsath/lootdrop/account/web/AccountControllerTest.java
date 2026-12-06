package com.omiranimsath.lootdrop.account.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import com.omiranimsath.lootdrop.account.AccountService;
import com.omiranimsath.lootdrop.account.AppUser;
import com.omiranimsath.lootdrop.account.EmailAlreadyRegisteredException;
import com.omiranimsath.lootdrop.account.SettingsChange;
import com.omiranimsath.lootdrop.account.SignedInUser;
import com.omiranimsath.lootdrop.account.WrongPasswordException;
import com.omiranimsath.lootdrop.security.SecurityConfig;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.MapSession;
import org.springframework.session.Session;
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

    @MockitoBean
    private FindByIndexNameSessionRepository<Session> sessions;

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
        void saysWhichFieldsFailedSoAFormCanMarkThemButNeverEchoesTheValues() {
            var response = assertThat(register("""
                    { "email": "not-an-email", "password": "too short", "displayName": "Ana" }"""));

            response.hasStatus(400).bodyJson().isLenientlyEqualTo("""
                    { "code": "VALIDATION_FAILED",
                      "detail": "Check these fields: email must be a well-formed email address; password size must be between 10 and 72.",
                      "errors": [ { "field": "password", "message": "size must be between 10 and 72" },
                                  { "field": "email", "message": "must be a well-formed email address" } ] }""");
            response.bodyText().doesNotContain("too short").doesNotContain("not-an-email");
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

    @Nested
    class UpdateSettings {

        private static final String WEBHOOK = "https://discord.com/api/webhooks/123456789/secret-token_abc";

        private final AppUser ana = savedUser(7);

        private MvcTestResult patch(String json) {
            return mvc.patch().uri("/me").with(user(new SignedInUser(ana))).with(csrf())
                    .contentType(MediaType.APPLICATION_JSON).content(json).exchange();
        }

        @Test
        void needsSignIn() {
            assertThat(mvc.patch().uri("/me").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .hasStatus(401);
            verifyNoInteractions(accounts);
        }

        @Test
        void passesTheChangeOnAndReturnsTheNewProfileWithoutTheWebhook() {
            ana.setDiscordWebhookEncrypted("v1:AAAA");
            when(accounts.updateSettings(eq(7L), any())).thenReturn(ana);

            assertThat(patch("""
                    { "countryCode": " us ", "discordWebhookUrl": "%s" }""".formatted(WEBHOOK)))
                    .hasStatusOk()
                    .bodyJson().satisfies(json -> {
                        assertThat(json).extractingPath("$.discordWebhookConfigured").isEqualTo(true);
                        assertThat(json).doesNotHavePath("$.discordWebhookUrl");
                        assertThat(json).doesNotHavePath("$.discordWebhookEncrypted");
                    });
            verify(accounts).updateSettings(7, new SettingsChange(null, "US", null, null, WEBHOOK));
        }

        @Test
        void anEmptyWebhookIsAllowedToRemoveIt() {
            when(accounts.updateSettings(eq(7L), any())).thenReturn(ana);

            assertThat(patch("{ \"discordWebhookUrl\": \"\" }")).hasStatusOk();
            verify(accounts).updateSettings(7, new SettingsChange(null, null, null, null, ""));
        }

        @ParameterizedTest
        @ValueSource(strings = {
                // Webhooks only to Discord, over HTTPS: otherwise alerts could be sent anywhere.
                "{ \"discordWebhookUrl\": \"https://evil.example/api/webhooks/1/abc\" }",
                "{ \"discordWebhookUrl\": \"http://discord.com/api/webhooks/1/abc\" }",
                "{ \"discordWebhookUrl\": \"https://discord.com.evil.example/api/webhooks/1/abc\" }",
                "{ \"discordWebhookUrl\": \"https://discord.com/api/webhooks/1/abc?wait=true\" }",
                "{ \"countryCode\": \"XX\" }",
                "{ \"countryCode\": \"Sri Lanka\" }",
                "{ \"displayName\": \"   \" }",
                // 51 characters, one over the limit.
                "{ \"displayName\": \"xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx\" }"
        })
        void rejectsInvalidInput(String json) {
            assertThat(patch(json)).hasStatus(400).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
            verifyNoInteractions(accounts);
        }
    }

    @Nested
    class DeleteAccount {

        private final AppUser ana = savedUser(7);

        private MvcTestResult delete(String password) {
            return mvc.delete().uri("/me").with(user(new SignedInUser(ana))).with(csrf())
                    .contentType(MediaType.APPLICATION_JSON).content("{ \"password\": \"%s\" }".formatted(password))
                    .exchange();
        }

        @Test
        void deletesTheAccountAndEverySessionItHas() {
            when(accounts.deleteAccount(7, PASSWORD)).thenReturn("ana@example.com");
            when(sessions.findByPrincipalName("ana@example.com"))
                    .thenReturn(Map.of("laptop", new MapSession("laptop"), "phone", new MapSession("phone")));

            assertThat(delete(PASSWORD)).hasStatus(204);
            verify(sessions).deleteById("laptop");
            verify(sessions).deleteById("phone");
        }

        @Test
        void aWrongPasswordIs403AndSignsNothingOut() {
            when(accounts.deleteAccount(anyLong(), anyString())).thenThrow(new WrongPasswordException());

            assertThat(delete("wrong password here"))
                    .hasStatus(403)
                    .bodyJson().extractingPath("$.code").isEqualTo("WRONG_PASSWORD");
            verifyNoInteractions(sessions);
        }

        @Test
        void aMissingPasswordIs400() {
            assertThat(mvc.delete().uri("/me").with(user(new SignedInUser(ana))).with(csrf())
                    .contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .hasStatus(400);
            verifyNoInteractions(accounts);
        }

        @Test
        void withoutACsrfTokenIs403() {
            assertThat(mvc.delete().uri("/me").with(user(new SignedInUser(ana)))
                    .contentType(MediaType.APPLICATION_JSON).content("{ \"password\": \"x\" }"))
                    .hasStatus(403)
                    .bodyJson().extractingPath("$.code").isEqualTo("CSRF_TOKEN_INVALID");
            verifyNoInteractions(accounts);
        }
    }
}
