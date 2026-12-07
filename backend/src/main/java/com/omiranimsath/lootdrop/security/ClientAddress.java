package com.omiranimsath.lootdrop.security;

import jakarta.servlet.http.HttpServletRequest;
import org.jspecify.annotations.Nullable;

/**
 * Works out the IP address of the person making a request, for limiting sign-in attempts per
 * address. See {@link EdgeProperties#clientAddressHeader()} for why behind CloudFront it comes
 * from a header.
 */
final class ClientAddress {

    private final @Nullable String header;

    ClientAddress(EdgeProperties edge) {
        this.header = edge.clientAddressHeader();
    }

    String of(HttpServletRequest request) {
        if (header != null) {
            String value = request.getHeader(header);
            if (value != null && !value.isBlank()) {
                return withoutPort(value.strip());
            }
        }
        // No header: a direct connection (locally), or the load balancer's own health check.
        return request.getRemoteAddr();
    }

    /**
     * "198.51.100.10:46532" → "198.51.100.10", and "2001:db8::1:46532" → "2001:db8::1".
     * CloudFront always adds the port, so the part after the last colon is the port.
     */
    private static String withoutPort(String addressAndPort) {
        int colon = addressAndPort.lastIndexOf(':');
        return colon > 0 ? addressAndPort.substring(0, colon) : addressAndPort;
    }
}
