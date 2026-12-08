package com.omiranimsath.lootdrop.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

class ClientAddressTest {

    private static final String HEADER = "CloudFront-Viewer-Address";

    private static MockHttpServletRequest request(@Nullable String viewerAddress) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("10.0.1.25"); // the load balancer
        if (viewerAddress != null) {
            request.addHeader(HEADER, viewerAddress);
        }
        return request;
    }

    @Test
    void behindCloudFrontTheVisitorsAddressComesFromTheHeaderWithoutThePort() {
        ClientAddress address = new ClientAddress(new EdgeProperties(HEADER, true));

        assertThat(address.of(request("198.51.100.10:46532"))).isEqualTo("198.51.100.10");
        assertThat(address.of(request("2001:db8:85a3::8a2e:370:7334:46532"))).isEqualTo("2001:db8:85a3::8a2e:370:7334");
    }

    @Test
    void withoutTheHeaderItIsTheConnectionsAddress() {
        // The load balancer's own health checks don't pass through CloudFront.
        assertThat(new ClientAddress(new EdgeProperties(HEADER, true)).of(request(null))).isEqualTo("10.0.1.25");
    }

    @Test
    void locallyTheHeaderIsIgnoredSoNobodyCanChooseTheirAddress() {
        ClientAddress address = new ClientAddress(new EdgeProperties(" ", false));

        assertThat(address.of(request("198.51.100.10:46532"))).isEqualTo("10.0.1.25");
    }
}
