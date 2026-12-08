package com.omiranimsath.lootdrop.security;

import java.time.Duration;
import java.util.Objects;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Limits on failed sign-ins, bound from {@code lootdrop.security.login.*}.
 *
 * @param maxFailuresPerEmail failed sign-ins for one email before that email is blocked
 * @param maxFailuresPerIp    failed sign-ins from one IP address, for any emails, before that address is blocked
 * @param window              how long failures are counted, and so the longest a block lasts
 */
@ConfigurationProperties("lootdrop.security.login")
public record LoginRateLimitProperties(int maxFailuresPerEmail, int maxFailuresPerIp, Duration window) {

    public LoginRateLimitProperties {
        if (maxFailuresPerEmail < 1 || maxFailuresPerIp < 1) {
            throw new IllegalArgumentException("lootdrop.security.login limits must be at least 1");
        }
        Objects.requireNonNull(window, "lootdrop.security.login.window");
    }
}
