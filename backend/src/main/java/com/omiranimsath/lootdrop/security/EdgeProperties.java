package com.omiranimsath.lootdrop.security;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * How requests reach the API, bound from {@code lootdrop.edge.*}. Locally the browser talks to
 * the API directly (through the Vite proxy), so both are off. On AWS a request passes through
 * CloudFront and then the load balancer, which changes two things:
 *
 * @param clientAddressHeader the request header holding the visitor's own IP address, as
 *                            {@code address:port}. Behind proxies the connection comes from the
 *                            load balancer, so {@code getRemoteAddr()} is the same for everyone.
 *                            CloudFront puts the visitor's address in
 *                            {@code CloudFront-Viewer-Address}. Only safe to trust because the
 *                            load balancer accepts requests from CloudFront alone; otherwise
 *                            anyone could send the header with a made-up address. Empty: use the
 *                            connection's address.
 * @param secureCookies       mark the session and CSRF cookies Secure, so the browser sends them
 *                            only over HTTPS. The browser reaches CloudFront over HTTPS, but the
 *                            API itself is called over plain HTTP from inside AWS, so Spring
 *                            can't tell on its own.
 */
@ConfigurationProperties("lootdrop.edge")
public record EdgeProperties(@Nullable String clientAddressHeader, boolean secureCookies) {

    public EdgeProperties {
        if (clientAddressHeader != null && clientAddressHeader.isBlank()) {
            clientAddressHeader = null;
        }
    }
}
