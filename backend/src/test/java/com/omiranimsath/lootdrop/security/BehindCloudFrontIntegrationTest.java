package com.omiranimsath.lootdrop.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.omiranimsath.lootdrop.support.BrowserSession;
import com.omiranimsath.lootdrop.support.PostgresTestConfiguration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.client.RestTestClient;

/**
 * The API with the edge settings it has on AWS (application-aws.yml), where every request comes
 * through CloudFront and the load balancer. In these tests every request comes from 127.0.0.1,
 * just as on AWS every request comes from the load balancer.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = {
        "lootdrop.edge.client-address-header=CloudFront-Viewer-Address",
        "lootdrop.edge.secure-cookies=true",
        "server.servlet.session.cookie.secure=true",
})
@AutoConfigureRestTestClient
@Import(PostgresTestConfiguration.class)
class BehindCloudFrontIntegrationTest {

    private static final String VIEWER_ADDRESS = "CloudFront-Viewer-Address";
    private static final String PASSWORD = "correct horse battery";

    @Autowired
    private RestTestClient client;

    @Test
    void cookiesAreOnlySentOverHttpsAlthoughTheApiItselfIsCalledOverHttp() {
        client.get().uri("/me").exchange()
                .expectHeader().value(HttpHeaders.SET_COOKIE, cookie -> assertThat(cookie)
                        .startsWith(BrowserSession.CSRF_COOKIE + "=").contains("Secure"));

        BrowserSession.signedIn(client, "sec@example.com", PASSWORD);
        List<String> signInCookies = BrowserSession.open(client).signIn("sec@example.com", PASSWORD)
                .expectStatus().isNoContent()
                .returnResult().getResponseHeaders().get(HttpHeaders.SET_COOKIE);
        assertThat(signInCookies)
                .anySatisfy(cookie -> assertThat(cookie).startsWith("SESSION=").contains("Secure").contains("HttpOnly"))
                .allSatisfy(cookie -> assertThat(cookie).contains("Secure"));
    }

    @Test
    void failedSignInsAreCountedPerVisitorNotPerConnection() {
        BrowserSession attacker = BrowserSession.open(client).withHeader(VIEWER_ADDRESS, "198.51.100.10:46532");
        for (int i = 0; i < 20; i++) {
            attacker.signIn("victim" + i + "@example.com", "guess " + i).expectStatus().isUnauthorized();
        }
        attacker.signIn("victim@example.com", "one more guess").expectStatus().isEqualTo(429);

        // Another visitor arrives over the same connections but is not blocked: the limit follows
        // the address CloudFront saw, not the load balancer's.
        BrowserSession someoneElse = BrowserSession.open(client).withHeader(VIEWER_ADDRESS, "2001:db8::7:51000");
        someoneElse.signIn("victim@example.com", "an honest typo").expectStatus().isUnauthorized();
    }
}
