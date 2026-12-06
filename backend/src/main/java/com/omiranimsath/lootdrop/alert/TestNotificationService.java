package com.omiranimsath.lootdrop.alert;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.omiranimsath.lootdrop.account.AccountNotFoundException;
import com.omiranimsath.lootdrop.account.AccountService;
import com.omiranimsath.lootdrop.account.AppUser;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * "Send a test alert" in settings: sends a sample alert right away on every channel the user
 * turned on, so they can see that their email and Discord webhook work. It doesn't go through the
 * outbox and queue: the user is waiting for the answer, and nothing needs to be retried.
 *
 * <p>Each send costs an email or a Discord post, so a user can ask once per cooldown (a minute).
 * The cooldown is kept in this API instance's memory; with several instances a user could ask
 * once on each, which is still a small, fixed number.
 */
@Service
public class TestNotificationService {

    /** @param error why it failed, in words for the user; null if it was sent */
    public record ChannelResult(NotificationChannel channel, boolean sent, @Nullable String error) {
    }

    private static final Logger log = LoggerFactory.getLogger(TestNotificationService.class);
    private static final int MAX_TRACKED_USERS = 100_000;

    private final AccountService accounts;
    private final EmailNotifier email;
    private final DiscordNotifier discord;
    private final NotificationProperties properties;
    private final Clock clock;
    // User ID to the time of their last test. An entry expires after the cooldown.
    private final Cache<Long, Instant> lastTest;

    @Autowired
    public TestNotificationService(AccountService accounts, EmailNotifier email, DiscordNotifier discord,
            NotificationProperties properties) {
        this(accounts, email, discord, properties, Clock.systemUTC());
    }

    TestNotificationService(AccountService accounts, EmailNotifier email, DiscordNotifier discord,
            NotificationProperties properties, Clock clock) {
        this.accounts = accounts;
        this.email = email;
        this.discord = discord;
        this.properties = properties;
        this.clock = clock;
        this.lastTest = Caffeine.newBuilder()
                .maximumSize(MAX_TRACKED_USERS)
                .expireAfterWrite(properties.testCooldown())
                .build();
    }

    /**
     * @throws NoAlertChannelsException          if email alerts are off and there is no webhook
     * @throws TooManyTestNotificationsException if the last test was less than the cooldown ago
     */
    public List<ChannelResult> send(long userId) {
        AppUser user = accounts.find(userId).orElseThrow(AccountNotFoundException::new);
        List<NotificationChannel> channels = AlertService.channels(user);
        if (channels.isEmpty()) {
            throw new NoAlertChannelsException();
        }
        Instant now = clock.instant();
        // putIfAbsent is atomic: of two requests at the same moment, only one gets through.
        Instant previous = lastTest.asMap().putIfAbsent(userId, now);
        if (previous != null) {
            Duration wait = Duration.between(now, previous.plus(properties.testCooldown()));
            throw new TooManyTestNotificationsException(wait.isNegative() ? Duration.ZERO : wait);
        }

        AlertMessage message = new AlertMessage("Test alert from LootDrop",
                "Your alerts work. When a game on your watchlist matches one of your rules, the alert arrives here.",
                List.of(), properties.webBaseUrl().resolve("/watchlist").toString(), null, null);
        List<ChannelResult> results = new ArrayList<>(channels.size());
        for (NotificationChannel channel : channels) {
            results.add(sendOne(user, channel, message));
        }
        return results;
    }

    /** What went wrong, for the user: the technical message stays in the log. */
    private static String reason(NotificationChannel channel, DeliveryException e) {
        return switch (channel) {
            case EMAIL -> e.isPermanent() ? "The mail service rejected the email to this address."
                    : "The email could not be sent right now. Try again in a minute.";
            case DISCORD -> e.isPermanent() ? "Discord rejected the webhook. Check that it still exists, or save a new one."
                    : "Discord could not be reached right now. Try again in a minute.";
        };
    }

    private ChannelResult sendOne(AppUser user, NotificationChannel channel, AlertMessage message) {
        try {
            switch (channel) {
                case EMAIL -> email.send(user.getEmail(), message);
                case DISCORD -> discord.send(accounts.discordWebhookUrl(user).orElseThrow(), message);
            }
            return new ChannelResult(channel, true, null);
        } catch (DeliveryException e) {
            log.warn("Test notification by {} failed for user {}: {}", channel, user.getId(), e.getMessage());
            return new ChannelResult(channel, false, reason(channel, e));
        } catch (IllegalStateException e) {
            return new ChannelResult(channel, false, "The saved webhook could not be read. Save it again in settings.");
        }
    }
}
