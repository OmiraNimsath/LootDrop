package com.omiranimsath.lootdrop.alert;

import java.net.URI;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Alert delivery settings, bound from {@code lootdrop.notifications}.
 *
 * @param maxAttempts     tries before an alert is given up as FAILED
 * @param relayBatchSize  the most outbox rows the relay queues per run
 * @param requeueAfter    a PENDING alert queued longer ago than this is queued again; this
 *                        recovers alerts whose queue message was lost
 * @param webBaseUrl      the frontend's address, for links in alerts
 * @param discordBaseUrl  where Discord webhooks are sent. Only the path of a user's webhook URL
 *                        is used, so alerts can only ever go to this host.
 * @param testCooldown    how long a user waits between test notifications
 * @param mail            email settings
 */
@ConfigurationProperties("lootdrop.notifications")
public record NotificationProperties(
        int maxAttempts,
        int relayBatchSize,
        Duration requeueAfter,
        URI webBaseUrl,
        URI discordBaseUrl,
        Duration testCooldown,
        Mail mail) {

    /**
     * @param transport "smtp" (Mailpit locally) or "ses" (Amazon SES on AWS)
     * @param from      the sender address; on AWS it must be verified in SES
     */
    public record Mail(String transport, String from) {
    }
}
