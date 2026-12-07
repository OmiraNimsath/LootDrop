package com.omiranimsath.lootdrop;

import static org.assertj.core.api.Assertions.assertThat;

import com.omiranimsath.lootdrop.support.PostgresTestConfiguration;
import com.omiranimsath.lootdrop.web.RequestIdFilter;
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
 * ({@code http://localhost:<port>/api}), so most tests use short paths like {@code /actuator/health}.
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

        client.get().uri(root + "/api/actuator/health").exchange().expectStatus().isOk();
        client.get().uri(root + "/actuator/health").exchange().expectStatus().isNotFound();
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
    void everyResponseCarriesARequestIdForFindingItsLogs() {
        client.get().uri("/actuator/health").exchange()
                .expectHeader().value(RequestIdFilter.HEADER, id -> assertThat(id).hasSize(36)); // a new UUID

        // An ID from a proxy in front is kept, so its logs and ours share one ID...
        client.get().uri("/actuator/health").header(RequestIdFilter.HEADER, "Root-1-abc.def_42").exchange()
                .expectHeader().valueEquals(RequestIdFilter.HEADER, "Root-1-abc.def_42");
        // ...but not arbitrary text, which would end up in the logs.
        client.get().uri("/actuator/health").header(RequestIdFilter.HEADER, "x\" injected=1").exchange()
                .expectHeader().value(RequestIdFilter.HEADER, id -> assertThat(id).hasSize(36));
    }

    @Test
    void theApiDescribesItselfForAnyoneToRead() {
        client.get().uri("/v3/api-docs").exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.info.title").isEqualTo("LootDrop API")
                .jsonPath("$.paths['/watches'].get").exists()
                .jsonPath("$.paths['/epic/free-games'].get").exists();

        client.get().uri("/swagger-ui/index.html").exchange().expectStatus().isOk();
    }
}
