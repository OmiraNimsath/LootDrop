package com.omiranimsath.lootdrop.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.omiranimsath.lootdrop.support.BrowserSession;
import com.omiranimsath.lootdrop.support.PostgresTestConfiguration;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.core.Authentication;
import org.springframework.test.web.servlet.client.RestTestClient;

/**
 * Registering, signing in and out over real HTTP with real cookies, against PostgreSQL. Sessions
 * are stored in PostgreSQL too (Spring Session JDBC). The database is shared by the tests in this
 * class, so each test uses its own email address.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
@Import(PostgresTestConfiguration.class)
class AuthFlowIntegrationTest {

    private static final String PASSWORD = "correct horse battery";
    /** Spring Session's cookie name; the servlet container's own would be JSESSIONID. */
    private static final String SESSION_COOKIE = "SESSION";

    @Autowired
    private RestTestClient client;

    @Autowired
    private AccountService accounts;

    @Autowired
    private AuthenticationConfiguration authentication;

    @Autowired
    private JdbcClient jdbc;

    @Test
    void theFirstResponseGivesTheBrowserACsrfTokenCookie() {
        BrowserSession browser = new BrowserSession(client);

        browser.get("/me")
                .expectStatus().isUnauthorized()
                .expectHeader().contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody().jsonPath("$.code").isEqualTo("UNAUTHENTICATED");

        assertThat(browser.cookie(BrowserSession.CSRF_COOKIE)).isNotBlank();
    }

    @Test
    void theCsrfCookieIsReadableFromEveryPageNotOnlyUnderApi() {
        // The pages live at "/", "/watchlist"...; a cookie with Path=/api would be invisible to their JavaScript.
        client.get().uri("/me").exchange()
                .expectHeader().value(HttpHeaders.SET_COOKIE, cookie -> assertThat(cookie)
                        .startsWith(BrowserSession.CSRF_COOKIE + "=").contains("Path=/").doesNotContain("Path=/api"));
    }

    @Test
    void registerThenSignInThenSeeTheProfile() {
        BrowserSession browser = BrowserSession.open(client);

        browser.postJson("/auth/register",
                        Map.of("email", "  Ana@Example.com ", "password", PASSWORD, "displayName", "Ana"))
                .expectStatus().isCreated()
                .expectBody()
                .jsonPath("$.email").isEqualTo("ana@example.com")
                .jsonPath("$.displayName").isEqualTo("Ana")
                .jsonPath("$.countryCode").isEqualTo("LK")
                .jsonPath("$.emailAlerts").isEqualTo(true)
                .jsonPath("$.epicAlerts").isEqualTo(false)
                .jsonPath("$.passwordHash").doesNotExist();

        browser.signIn("ANA@example.com", PASSWORD)
                .expectStatus().isNoContent()
                .expectCookie().httpOnly(SESSION_COOKIE, true)
                .expectCookie().sameSite(SESSION_COOKIE, "Lax");

        browser.get("/me")
                .expectStatus().isOk()
                .expectBody().jsonPath("$.email").isEqualTo("ana@example.com");
    }

    @Test
    void signingOutEndsTheSessionOnTheServer() {
        BrowserSession browser = BrowserSession.signedIn(client, "ben@example.com", PASSWORD);
        String sessionId = browser.cookie(SESSION_COOKIE);
        browser.get("/me").expectStatus().isOk();

        browser.post("/auth/logout").expectStatus().isNoContent();

        // The browser is told to delete the cookie...
        assertThat(browser.cookie(SESSION_COOKIE)).isNull();
        browser.get("/me").expectStatus().isUnauthorized();
        // ...and a copy kept by anyone else is useless, because the server deleted the session.
        client.get().uri("/me").cookie(SESSION_COOKIE, sessionId).exchange().expectStatus().isUnauthorized();
    }

    @Test
    void sessionsAreStoredInPostgresUntilSignOut() {
        BrowserSession browser = BrowserSession.signedIn(client, "hal@example.com", PASSWORD);

        assertThat(sessionsOf("hal@example.com")).isEqualTo(1);

        browser.post("/auth/logout").expectStatus().isNoContent();

        assertThat(sessionsOf("hal@example.com")).isZero();
    }

    @Test
    void anEmailLongerThanSpringSessionsDefaultColumnCanSignIn() {
        // 137 characters. Spring Session's own schema allows only 100 for the sign-in name.
        String longEmail = "a".repeat(64) + "@" + "b".repeat(60) + ".example.com";

        BrowserSession browser = BrowserSession.signedIn(client, longEmail, PASSWORD);

        browser.get("/me").expectStatus().isOk().expectBody().jsonPath("$.email").isEqualTo(longEmail);
    }

    private long sessionsOf(String email) {
        return jdbc.sql("SELECT count(*) FROM spring_session WHERE principal_name = ?")
                .param(email)
                .query(Long.class)
                .single();
    }

    @Test
    void aWrongPasswordAndAnUnknownEmailGetTheSameAnswer() {
        BrowserSession browser = BrowserSession.open(client);
        browser.postJson("/auth/register", Map.of("email", "cara@example.com", "password", PASSWORD, "displayName", "Cara"))
                .expectStatus().isCreated();

        browser.signIn("cara@example.com", "not the password")
                .expectStatus().isUnauthorized()
                .expectBody().jsonPath("$.code").isEqualTo("BAD_CREDENTIALS");
        browser.signIn("nobody@example.com", PASSWORD)
                .expectStatus().isUnauthorized()
                .expectBody().jsonPath("$.code").isEqualTo("BAD_CREDENTIALS");
    }

    @Test
    void fiveWrongPasswordsBlockSignInForThatEmailEvenWithTheRightPassword() {
        BrowserSession browser = BrowserSession.open(client);
        browser.postJson("/auth/register", Map.of("email", "ida@example.com", "password", PASSWORD, "displayName", "Ida"))
                .expectStatus().isCreated();
        for (int i = 0; i < 5; i++) {
            browser.signIn("ida@example.com", "wrong guess " + i).expectStatus().isUnauthorized();
        }

        browser.signIn("ida@example.com", PASSWORD)
                .expectStatus().isEqualTo(429)
                .expectHeader().exists("Retry-After")
                .expectBody().jsonPath("$.code").isEqualTo("TOO_MANY_ATTEMPTS");

        // Other accounts are not affected.
        BrowserSession.signedIn(client, "jon@example.com", PASSWORD).get("/me").expectStatus().isOk();
    }

    @Test
    void anEmailCanOnlyBeRegisteredOnceInAnyLetterCase() {
        BrowserSession browser = BrowserSession.open(client);
        Map<String, String> first = Map.of("email", "dev@example.com", "password", PASSWORD, "displayName", "Dev");
        Map<String, String> again = Map.of("email", "DEV@example.com", "password", PASSWORD, "displayName", "Dev");

        browser.postJson("/auth/register", first).expectStatus().isCreated();

        browser.postJson("/auth/register", again)
                .expectStatus().isEqualTo(409)
                .expectBody().jsonPath("$.code").isEqualTo("EMAIL_TAKEN");
    }

    @Test
    void aPostWithTheCsrfCookieButWithoutTheHeaderIsRejected() {
        // A forged request from another site carries the browser's cookies, but that site can't
        // read the token, so it can't put it in the header.
        String token = BrowserSession.open(client).cookie(BrowserSession.CSRF_COOKIE);

        client.post().uri("/auth/register")
                .cookie(BrowserSession.CSRF_COOKIE, token)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("email", "eve@example.com", "password", PASSWORD, "displayName", "Eve"))
                .exchange()
                .expectStatus().isForbidden()
                .expectBody().jsonPath("$.code").isEqualTo("CSRF_TOKEN_INVALID");
    }

    @Test
    void signingInReplacesTheCsrfToken() {
        BrowserSession browser = BrowserSession.open(client);
        browser.postJson("/auth/register", Map.of("email", "fay@example.com", "password", PASSWORD, "displayName", "Fay"))
                .expectStatus().isCreated();
        String before = browser.cookie(BrowserSession.CSRF_COOKIE);

        browser.signIn("fay@example.com", PASSWORD).expectStatus().isNoContent();
        browser.get("/me").expectStatus().isOk();

        assertThat(browser.cookie(BrowserSession.CSRF_COOKIE)).isNotBlank().isNotEqualTo(before);
        // And the new token works.
        browser.post("/auth/logout").expectStatus().isNoContent();
    }

    @Test
    void whatTheSessionKeepsHasTheAccountIdButNotThePasswordHash() throws Exception {
        accounts.register("gus@example.com", PASSWORD, "Gus");

        Authentication signedIn = authentication.getAuthenticationManager()
                .authenticate(UsernamePasswordAuthenticationToken.unauthenticated("GUS@example.com", PASSWORD));

        assertThat(signedIn.getCredentials()).isNull();
        assertThat(signedIn.getPrincipal()).isInstanceOfSatisfying(SignedInUser.class, user -> {
            assertThat(user.getUserId()).isPositive();
            assertThat(user.getUsername()).isEqualTo("gus@example.com");
            assertThat(user.getPassword()).isNull();
        });
    }

    @Test
    void settingsAreSavedAndTheWebhookIsStoredOnlyEncrypted() {
        String webhook = "https://discord.com/api/webhooks/123456789/secret-token_abc";
        BrowserSession browser = BrowserSession.signedIn(client, "ivy@example.com", PASSWORD);

        browser.patchJson("/me", Map.of("displayName", "Ivy", "countryCode", "us", "discordWebhookUrl", webhook))
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.displayName").isEqualTo("Ivy")
                .jsonPath("$.countryCode").isEqualTo("US")
                .jsonPath("$.discordWebhookConfigured").isEqualTo(true)
                .jsonPath("$.discordWebhookUrl").doesNotExist();

        // Saved: a fresh request reads it back from the database.
        browser.get("/me").expectStatus().isOk().expectBody().jsonPath("$.countryCode").isEqualTo("US");

        String stored = jdbc.sql("SELECT discord_webhook_enc FROM app_user WHERE email = ?")
                .param("ivy@example.com").query(String.class).single();
        assertThat(stored).startsWith("v1:").doesNotContain("discord.com").doesNotContain("secret-token");
        assertThat(accounts.discordWebhookUrl(userId("ivy@example.com"))).contains(webhook);

        browser.patchJson("/me", Map.of("discordWebhookUrl", ""))
                .expectStatus().isOk()
                .expectBody().jsonPath("$.discordWebhookConfigured").isEqualTo(false);
        assertThat(accounts.discordWebhookUrl(userId("ivy@example.com"))).isEmpty();
    }

    @Test
    void theDatabaseRefusesAPlainWebhookUrl() {
        BrowserSession.signedIn(client, "kim@example.com", PASSWORD);

        assertThatThrownBy(() -> jdbc.sql("UPDATE app_user SET discord_webhook_enc = ? WHERE email = ?")
                .params("https://discord.com/api/webhooks/1/abc", "kim@example.com").update())
                .hasMessageContaining("app_user_discord_webhook_enc_check");
    }

    @Test
    void deletingTheAccountSignsOutEverywhereAndFreesTheEmail() {
        BrowserSession laptop = BrowserSession.signedIn(client, "una@example.com", PASSWORD);
        BrowserSession phone = BrowserSession.open(client);
        phone.signIn("una@example.com", PASSWORD).expectStatus().isNoContent();
        assertThat(sessionsOf("una@example.com")).isEqualTo(2);

        laptop.deleteJson("/me", Map.of("password", "not the password"))
                .expectStatus().isForbidden()
                .expectBody().jsonPath("$.code").isEqualTo("WRONG_PASSWORD");
        phone.get("/me").expectStatus().isOk();

        laptop.deleteJson("/me", Map.of("password", PASSWORD)).expectStatus().isNoContent();

        assertThat(laptop.cookie(SESSION_COOKIE)).isNull();
        laptop.get("/me").expectStatus().isUnauthorized();
        phone.get("/me").expectStatus().isUnauthorized();
        assertThat(sessionsOf("una@example.com")).isZero();
        assertThat(jdbc.sql("SELECT count(*) FROM app_user WHERE email = ?").param("una@example.com")
                .query(Long.class).single()).isZero();
        BrowserSession.signedIn(client, "una@example.com", PASSWORD).get("/me").expectStatus().isOk();
    }

    private long userId(String email) {
        return jdbc.sql("SELECT id FROM app_user WHERE email = ?").param(email).query(Long.class).single();
    }
}
