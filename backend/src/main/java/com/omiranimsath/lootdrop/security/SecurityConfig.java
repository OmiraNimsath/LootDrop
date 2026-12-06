package com.omiranimsath.lootdrop.security;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.CsrfConfigurer;
import org.springframework.security.config.annotation.web.configurers.RequestCacheConfigurer;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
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
 * </ul>
 */
@Configuration(proxyBeanMethods = false)
public class SecurityConfig {

    @Bean
    SecurityFilterChain apiSecurity(HttpSecurity http,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptionResolver) {
        SecurityProblemHandler problems = new SecurityProblemHandler(exceptionResolver);
        http
                .authorizeHttpRequests(requests -> requests
                        .requestMatchers(HttpMethod.POST, "/auth/register").permitAll()
                        // The signed-out landing page previews games.
                        .requestMatchers("/games/**").permitAll()
                        .requestMatchers("/actuator/health/**", "/actuator/info").permitAll()
                        // M0 smoke-test endpoint; removed when the frontend stops using it.
                        .requestMatchers("/hello").permitAll()
                        .anyRequest().authenticated())
                // spa(): the token cookie is readable by JavaScript, and the token is accepted from the header.
                .csrf(CsrfConfigurer::spa)
                .addFilterAfter(new CsrfCookieFilter(), BasicAuthenticationFilter.class)
                // Spring's own form sign-in: POST email and password as form fields to /auth/login.
                // It also gives the session a new ID on sign-in, so an ID planted before sign-in
                // is useless (session fixation), and replaces the CSRF token.
                .formLogin(login -> login
                        // Setting a login page stops Spring from generating its own HTML one.
                        .loginPage("/auth/login")
                        .usernameParameter("email")
                        .successHandler((request, response, authentication) ->
                                response.setStatus(HttpServletResponse.SC_NO_CONTENT))
                        .failureHandler(problems)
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
