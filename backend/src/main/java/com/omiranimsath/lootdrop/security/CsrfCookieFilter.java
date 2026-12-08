package com.omiranimsath.lootdrop.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Makes sure every response gives the browser a CSRF token cookie if it doesn't have one yet.
 *
 * <p>Spring Security creates the token lazily, only when something reads it. Without this
 * filter, the frontend's first POST would have no token to send, and neither would the first
 * POST after signing in or out (both replace the token). Reading the token here creates it, and
 * the token repository then writes the {@code XSRF-TOKEN} cookie.
 */
class CsrfCookieFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (request.getAttribute(CsrfToken.class.getName()) instanceof CsrfToken token) {
            token.getToken();
        }
        chain.doFilter(request, response);
    }
}
