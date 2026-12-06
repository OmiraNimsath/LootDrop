package com.omiranimsath.lootdrop;

import com.omiranimsath.lootdrop.support.PostgresTestConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.client.RestTestClient;

/**
 * Starts the whole application on a random port and calls it over real HTTP,
 * which checks the configuration as well as the code.
 *
 * <p>The auto-configured client's base URL already includes the servlet context path
 * ({@code http://localhost:<port>/api}), so most tests use short paths like {@code /hello}.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
@Import(PostgresTestConfiguration.class)
class LootDropApplicationTests {

    @Autowired
    private RestTestClient client;

    @LocalServerPort
    private int port;

    @Test
    void endpointsAreServedOnlyUnderApiPrefix() {
        String root = "http://localhost:" + port;

        client.get().uri(root + "/api/hello").exchange().expectStatus().isOk();
        client.get().uri(root + "/hello").exchange().expectStatus().isNotFound();
    }

    @Test
    void healthEndpointReportsUp() {
        client.get().uri("/actuator/health")
                .exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.status").isEqualTo("UP");
    }

    @Test
    void readinessProbeIsExposed() {
        client.get().uri("/actuator/health/readiness")
                .exchange()
                .expectStatus().isOk();
    }

    @Test
    void helloEndpointIsServed() {
        client.get().uri("/hello")
                .exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.message").isEqualTo("Hello from LootDrop");
    }
}
