package com.omiranimsath.lootdrop.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.web.servlet.HandlerExceptionResolver;

/**
 * Spring Security rejects requests in servlet filters, before Spring MVC sees them, and by
 * default answers with an HTML page or a redirect to a login form. This hands those failures to
 * Spring MVC's exception handling instead, so ApiExceptionHandler writes the same problem-details
 * JSON for them as for every other error.
 */
class SecurityProblemHandler implements AuthenticationEntryPoint, AccessDeniedHandler, AuthenticationFailureHandler {

    private final HandlerExceptionResolver resolver;

    SecurityProblemHandler(HandlerExceptionResolver resolver) {
        this.resolver = resolver;
    }

    /** Not signed in, but the endpoint needs it. */
    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response, AuthenticationException e)
            throws IOException {
        resolve(request, response, e, HttpServletResponse.SC_UNAUTHORIZED);
    }

    /** Signed in or not, the request isn't allowed: for example, a missing or wrong CSRF token. */
    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, AccessDeniedException e)
            throws IOException {
        resolve(request, response, e, HttpServletResponse.SC_FORBIDDEN);
    }

    /** Sign-in failed: wrong email or password. */
    @Override
    public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
            AuthenticationException e) throws IOException {
        resolve(request, response, e, HttpServletResponse.SC_UNAUTHORIZED);
    }

    private void resolve(HttpServletRequest request, HttpServletResponse response, Exception e, int fallbackStatus)
            throws IOException {
        if (resolver.resolveException(request, response, null, e) == null) {
            response.sendError(fallbackStatus);
        }
    }
}
