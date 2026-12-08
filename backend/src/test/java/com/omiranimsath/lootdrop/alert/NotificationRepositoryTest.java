package com.omiranimsath.lootdrop.alert;

import static org.assertj.core.api.Assertions.assertThat;

import com.omiranimsath.lootdrop.account.AppUser;
import com.omiranimsath.lootdrop.account.AppUserRepository;
import com.omiranimsath.lootdrop.support.PostgresTestConfiguration;
import java.time.Instant;
import java.util.Objects;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;

@DataJpaTest
@Import(PostgresTestConfiguration.class)
class NotificationRepositoryTest {

    private static final Instant NOW = Instant.parse("2026-12-06T10:00:00Z");
    private static final String PAYLOAD = """
            {"gameId": 1, "gameName": "Hades", "price": {"currency": "USD", "initialMinor": 2499, "finalMinor": 1249, "discountPercent": 50}}""";

    @Autowired
    private NotificationRepository notifications;

    @Autowired
    private AppUserRepository users;

    private long user() {
        return Objects.requireNonNull(users.saveAndFlush(new AppUser("ann@example.com", "hash", "Ann", "LK", NOW)).getId());
    }

    @Test
    void theSameEventOnTheSameChannelIsAddedOnce() {
        long userId = user();

        assertThat(notifications.insertIfAbsent(userId, null, "DISCOUNT_STARTED", "EMAIL", PAYLOAD, "watch:1:check:1", NOW))
                .isEqualTo(1);
        assertThat(notifications.insertIfAbsent(userId, null, "DISCOUNT_STARTED", "EMAIL", PAYLOAD, "watch:1:check:1", NOW))
                .isZero();
        // The same event on another channel is a separate notification.
        assertThat(notifications.insertIfAbsent(userId, null, "DISCOUNT_STARTED", "DISCORD", PAYLOAD, "watch:1:check:1", NOW))
                .isEqualTo(1);
    }

    @Test
    void storesThePayloadAsJsonAndStartsPending() {
        long userId = user();
        notifications.insertIfAbsent(userId, null, "DISCOUNT_STARTED", "EMAIL", PAYLOAD, "watch:1:check:2", NOW);

        Notification saved = notifications.findByUserIdOrderByCreatedAtDescIdDesc(userId, PageRequest.of(0, 10))
                .getContent().getFirst();
        assertThat(saved.getStatus()).isEqualTo(NotificationStatus.PENDING);
        assertThat(saved.getAttempts()).isZero();
        assertThat(saved.getEventKey()).isEqualTo("watch:1:check:2");
        assertThat(saved.getPayload()).contains("\"gameName\": \"Hades\"");
    }

    @Test
    void givesUpAfterTheLastAttemptOrAtOnceWhenPermanent() {
        long userId = user();
        notifications.insertIfAbsent(userId, null, "DISCOUNT_STARTED", "EMAIL", PAYLOAD, "watch:1:check:3", NOW);
        notifications.insertIfAbsent(userId, null, "DISCOUNT_STARTED", "DISCORD", PAYLOAD, "watch:1:check:3", NOW);
        var rows = notifications.findByUserIdOrderByCreatedAtDescIdDesc(userId, PageRequest.of(0, 10)).getContent();
        Notification email = rows.stream().filter(n -> n.getChannel() == NotificationChannel.EMAIL).findFirst().orElseThrow();
        Notification discord = rows.stream().filter(n -> n.getChannel() == NotificationChannel.DISCORD).findFirst().orElseThrow();

        assertThat(email.recordFailure("timeout", false, 2)).isTrue();
        assertThat(email.recordFailure("timeout", false, 2)).isFalse();
        assertThat(email.getStatus()).isEqualTo(NotificationStatus.FAILED);
        assertThat(discord.recordFailure("Discord answered 404", true, 5)).isFalse();
        assertThat(discord.getStatus()).isEqualTo(NotificationStatus.FAILED);
        assertThat(discord.getAttempts()).isEqualTo(1);
    }
}
