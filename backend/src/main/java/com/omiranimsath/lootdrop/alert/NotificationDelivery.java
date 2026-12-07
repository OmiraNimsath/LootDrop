package com.omiranimsath.lootdrop.alert;

import com.omiranimsath.lootdrop.account.AccountService;
import com.omiranimsath.lootdrop.account.AppUser;
import com.omiranimsath.lootdrop.account.AppUserRepository;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/** Sends one notification from the outbox and records the outcome. */
@Service
public class NotificationDelivery {

    private static final Logger log = LoggerFactory.getLogger(NotificationDelivery.class);

    private final NotificationRepository notifications;
    private final AppUserRepository users;
    private final AccountService accounts;
    private final AlertMessages messages;
    private final EmailNotifier email;
    private final DiscordNotifier discord;
    private final NotificationProperties properties;
    private final JsonMapper json;
    private final MeterRegistry meters;

    public NotificationDelivery(NotificationRepository notifications, AppUserRepository users, AccountService accounts,
            AlertMessages messages, EmailNotifier email, DiscordNotifier discord, NotificationProperties properties,
            JsonMapper json, MeterRegistry meters) {
        this.notifications = notifications;
        this.users = users;
        this.accounts = accounts;
        this.messages = messages;
        this.email = email;
        this.discord = discord;
        this.properties = properties;
        this.json = json;
        this.meters = meters;
    }

    /**
     * Sends the notification unless it was sent already. The row stays locked while sending, so
     * a second copy of the queue message waits, then sees SENT and does nothing. The cost is one
     * database connection held for up to the send timeout (10 seconds).
     *
     * <p>If the email or Discord post goes out but the commit then fails, the alert is sent
     * again on the retry: delivery is "at least once", like the queue's.
     *
     * @return true if finished (sent, given up, or nothing to do); false if it should be tried again
     */
    @Transactional
    public boolean deliver(long notificationId) {
        Notification notification = notifications.findWithLockById(notificationId).orElse(null);
        if (notification == null || notification.getStatus() != NotificationStatus.PENDING) {
            return true; // sent already, given up, or deleted with its account
        }
        Instant now = Instant.now();
        try {
            send(notification);
            notification.markSent(now);
            count("lootdrop.alerts.sent", "Alerts delivered, by channel", notification);
            return true;
        } catch (DeliveryException e) {
            boolean retry = notification.recordFailure(e.getMessage(), e.isPermanent(), properties.maxAttempts());
            log.warn("Notification {} ({} by {}) failed, attempt {}: {}{}", notification.getId(), notification.getType(),
                    notification.getChannel(), notification.getAttempts(), e.getMessage(), retry ? "" : "; giving up");
            if (!retry) {
                count("lootdrop.alerts.failed", "Alerts given up on after failing, by channel", notification);
            }
            return !retry;
        }
    }

    /** The registry returns the same counter for the same name and channel, so this is cheap. */
    private void count(String name, String description, Notification notification) {
        Counter.builder(name)
                .description(description)
                .tag("channel", notification.getChannel().name())
                .register(meters)
                .increment();
    }

    private void send(Notification notification) {
        AppUser user = users.findById(notification.getUserId())
                .orElseThrow(() -> new DeliveryException("The account no longer exists", true));
        AlertMessage message;
        try {
            message = messages.write(notification.getType(), json.readValue(notification.getPayload(), AlertPayload.class));
        } catch (JacksonException e) {
            throw new DeliveryException("Unreadable alert payload: " + e.getOriginalMessage(), true, e);
        }
        switch (notification.getChannel()) {
            case EMAIL -> {
                if (!user.isEmailAlerts()) {
                    throw new DeliveryException("Email alerts were turned off before this was sent", true);
                }
                email.send(user.getEmail(), message);
            }
            case DISCORD -> discord.send(webhookUrl(user), message);
        }
    }

    private String webhookUrl(AppUser user) {
        try {
            return accounts.discordWebhookUrl(user)
                    .orElseThrow(() -> new DeliveryException("The Discord webhook was removed before this was sent", true));
        } catch (IllegalStateException e) {
            // Encrypted with another key, or changed in the database: retrying can't fix it.
            throw new DeliveryException("The saved Discord webhook could not be decrypted", true, e);
        }
    }
}
