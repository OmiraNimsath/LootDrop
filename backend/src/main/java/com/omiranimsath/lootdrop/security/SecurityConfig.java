package com.omiranimsath.lootdrop.security;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.RequestCacheConfigurer;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.servlet.HandlerExceptionResolver;

/**
 * Who may call what, and how signing in works. Paths are relative to the {@code /api} context path.
 *
 * <ul>
 *   <li><b>Sessions:</b> signing in creates a server-side session, and the browser keeps only an
 *       HttpOnly session cookie that JavaScript can't read. The frontend and API share one origin,
 *       so the cookie is sent automatically and no CORS is needed.
 *   <li><b>CSRF:</b> another site could make the browser send that cookie with a forged request,
 *       so every POST, PATCH and DELETE must also carry a token. The token is in the readable
 *       {@code XSRF-TOKEN} cookie, and the frontend copies it into an {@code X-XSRF-TOKEN} header,
 *       which another site can't do.
 *   <li><b>Errors:</b> 401 and 403 come back as problem-details JSON, never as redirects to an
 *       HTML login page.
 *   <li><b>Brute force:</b> too many failed sign-ins for one email or from one IP address are
 *       blocked for a while with 429 (see LoginAttemptLimiter).
 * </ul>
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({LoginRateLimitProperties.class, EdgeProperties.class})
public class SecurityConfig {

    static final String LOGIN_URL = "/auth/login";
    static final String EMAIL_PARAMETER = "email";

    @Bean
    SecurityFilterChain apiSecurity(HttpSecurity http, LoginAttemptLimiter loginLimiter, EdgeProperties edge,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptionResolver) {
        SecurityProblemHandler problems = new SecurityProblemHandler(exceptionResolver);
        RequestMatcher loginRequest = PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, LOGIN_URL);
        ClientAddress clientAddress = new ClientAddress(edge);
        http
                .authorizeHttpRequests(requests -> requests
                        .requestMatchers(HttpMethod.POST, "/auth/register").permitAll()
                        // The signed-out landing page previews games.
                        .requestMatchers("/games/**").permitAll()
                        // ...and this week's Epic free games.
                        .requestMatchers(HttpMethod.GET, "/epic/free-games").permitAll()
                        .requestMatchers("/actuator/health/**", "/actuator/info").permitAll()
                        // The API's OpenAPI description and the Swagger UI page that reads it.
                        .requestMatchers(HttpMethod.GET, "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                        .anyRequest().authenticated())
                // spa(): the token cookie is readable by JavaScript, and the token is accepted from the header.
                // The cookie's path is "/" rather than the default "/api": the pages are served from "/",
                // and JavaScript there can only read cookies whose path covers the page.
                .csrf(csrf -> csrf.spa().csrfTokenRepository(csrfTokens(edge.secureCookies())))
                .addFilterAfter(new CsrfCookieFilter(), BasicAuthenticationFilter.class)
                .addFilterBefore(new LoginRateLimitFilter(loginRequest, loginLimiter, clientAddress, exceptionResolver),
                        UsernamePasswordAuthenticationFilter.class)
                // Spring's own form sign-in: POST email and password as form fields to /auth/login.
                // It also gives the session a new ID on sign-in, so an ID planted before sign-in
                // is useless (session fixation), and replaces the CSRF token.
                .formLogin(login -> login
                        // Setting a login page stops Spring from generating its own HTML one.
                        .loginPage(LOGIN_URL)
                        .usernameParameter(EMAIL_PARAMETER)
                        .successHandler((request, response, authentication) -> {
                            loginLimiter.recordSuccess(request.getParameter(EMAIL_PARAMETER));
                            response.setStatus(HttpServletResponse.SC_NO_CONTENT);
                        })
                        .failureHandler((request, response, exception) -> {
                            loginLimiter.recordFailure(request.getParameter(EMAIL_PARAMETER), clientAddress.of(request));
                            problems.onAuthenticationFailure(request, response, exception);
                        })
                        .permitAll())
                .logout(logout -> logout
                        .logoutUrl("/auth/logout")
                        .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)))
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint(problems)
                        .accessDeniedHandler(problems))
                // By default a 401 stores the request in a new session, to redirect back after sign-in.
                // The frontend does its own navigation, so that would only create sessions for nothing.
                .requestCache(RequestCacheConfigurer::disable);
        return http.build();
    }

    private static CookieCsrfTokenRepository csrfTokens(boolean secure) {
        CookieCsrfTokenRepository tokens = CookieCsrfTokenRepository.withHttpOnlyFalse();
        tokens.setCookieCustomizer(cookie -> {
            cookie.path("/");
            if (secure) {
                cookie.secure(true); // otherwise Secure follows request.isSecure()
            }
        });
        return tokens;
    }

    @Bean
    LoginAttemptLimiter loginAttemptLimiter(LoginRateLimitProperties limits) {
        return new LoginAttemptLimiter(limits);
    }

    /**
     * Hashes passwords with BCrypt (slow on purpose, and salted) and prefixes each hash with
     * "{bcrypt}". The prefix lets a future, stronger algorithm be added without breaking
     * existing passwords.
     */
    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }
}
