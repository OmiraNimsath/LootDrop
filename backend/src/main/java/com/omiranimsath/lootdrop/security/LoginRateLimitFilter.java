package com.omiranimsath.lootdrop.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

/**
 * Runs before Spring Security checks a sign-in, and refuses it with 429 if this email or IP
 * address has failed too often recently. The password is not even checked, so a blocked
 * attacker learns nothing, and the server spends no time hashing.
 */
class LoginRateLimitFilter extends OncePerRequestFilter {

    private final RequestMatcher loginRequest;
    private final LoginAttemptLimiter limiter;
    private final ClientAddress clientAddress;
    private final HandlerExceptionResolver exceptionResolver;

    LoginRateLimitFilter(RequestMatcher loginRequest, LoginAttemptLimiter limiter, ClientAddress clientAddress,
            HandlerExceptionResolver exceptionResolver) {
        this.loginRequest = loginRequest;
        this.limiter = limiter;
        this.clientAddress = clientAddress;
        this.exceptionResolver = exceptionResolver;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !loginRequest.matches(request);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        try {
            limiter.checkAllowed(request.getParameter(SecurityConfig.EMAIL_PARAMETER), clientAddress.of(request));
        } catch (TooManyLoginAttemptsException e) {
            if (exceptionResolver.resolveException(request, response, null, e) == null) {
                response.sendError(429);
            }
            return;
        }
        chain.doFilter(request, response);
    }
}
