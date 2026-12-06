package com.omiranimsath.lootdrop.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.containers.GenericContainer;

/**
 * Mailpit, a fake SMTP server that keeps every email, for tests that send alert emails. Its
 * API ({@code /api/v1/messages}) lets a test read what arrived.
 */
@TestConfiguration(proxyBeanMethods = false)
public class MailpitTestConfiguration {

    public static final int SMTP_PORT = 1025;
    public static final int API_PORT = 8025;

    @Bean
    public GenericContainer<?> mailpit() {
        return new GenericContainer<>("axllent/mailpit:v1.34.1").withExposedPorts(SMTP_PORT, API_PORT);
    }

    @Bean
    public DynamicPropertyRegistrar mailpitSmtp(GenericContainer<?> mailpit) {
        return registry -> {
            registry.add("spring.mail.host", mailpit::getHost);
            registry.add("spring.mail.port", () -> mailpit.getMappedPort(SMTP_PORT));
        };
    }
}
