package com.omiranimsath.lootdrop.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Gives every request an ID and adds it to every log line written while handling it, so all the
 * lines of one request can be found together (a correlation ID). The ID is also sent back in the
 * {@code X-Request-Id} response header, so a user's error report or a browser's network tab leads
 * straight to the matching logs.
 *
 * <p>A caller may send its own {@code X-Request-Id}, for example a load balancer or a test,
 * and it is kept if it looks like an ID. Anything else is replaced, so nobody can write
 * arbitrary text into the logs through the header.
 *
 * <p>Runs before every other filter, Spring Security's included, so even a refused request
 * gets an ID.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestIdFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-Request-Id";
    /** The log field name; JSON logs on AWS show it as {@code requestId}. */
    public static final String MDC_KEY = "requestId";

    private static final Pattern SAFE_ID = Pattern.compile("[A-Za-z0-9._-]{8,64}");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String incoming = request.getHeader(HEADER);
        String id = incoming != null && SAFE_ID.matcher(incoming).matches() ? incoming : UUID.randomUUID().toString();
        MDC.put(MDC_KEY, id);
        response.setHeader(HEADER, id);
        try {
            chain.doFilter(request, response);
        } finally {
            // Threads are reused (and virtual threads may be too), so never leave the ID behind.
            MDC.remove(MDC_KEY);
        }
    }
}
