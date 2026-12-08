package com.omiranimsath.lootdrop.alert;

import com.omiranimsath.lootdrop.queue.SqsQueue;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/**
 * Moves new alerts from the outbox (the notification table) to the notifications queue, every
 * few seconds. Runs on one worker at a time (ShedLock).
 *
 * <p>The queue message is sent before the transaction commits. If the commit then fails, the
 * row is queued again on the next run, so the same alert can be on the queue twice; sending
 * checks the row's status under a lock, so it is still sent once. The opposite order could
 * lose an alert, which is worse.
 */
@Component
@Profile("worker")
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final JdbcClient jdbc;
    private final TransactionTemplate transaction;
    private final SqsQueue queue;
    private final NotificationProperties properties;
    private final JsonMapper json;

    public OutboxRelay(JdbcClient jdbc, TransactionTemplate transaction, @Qualifier("notificationQueue") SqsQueue queue,
            NotificationProperties properties, JsonMapper json) {
        this.jdbc = jdbc;
        this.transaction = transaction;
        this.queue = queue;
        this.properties = properties;
        this.json = json;
    }

    @Scheduled(fixedDelayString = "${lootdrop.notifications.relay-delay}",
            initialDelayString = "${lootdrop.notifications.relay-initial-delay:10s}")
    @SchedulerLock(name = "notification-outbox-relay", lockAtMostFor = "PT2M")
    public void relay() {
        Integer queued = transaction.execute(status -> relayBatch(Instant.now()));
        if (queued != null && queued > 0) {
            log.info("Queued {} notifications", queued);
        }
    }

    /**
     * Pending alerts not on the queue yet, or put on it so long ago that the message was
     * probably lost. SKIP LOCKED passes over a row that is being sent right now.
     */
    private int relayBatch(Instant now) {
        OffsetDateTime requeueBefore = now.minus(properties.requeueAfter()).atOffset(ZoneOffset.UTC);
        List<Long> ids = jdbc.sql("""
                        SELECT id FROM notification
                        WHERE status = 'PENDING' AND (queued_at IS NULL OR queued_at < :requeueBefore)
                        ORDER BY created_at
                        LIMIT :limit
                        FOR UPDATE SKIP LOCKED""")
                .param("requeueBefore", requeueBefore)
                .param("limit", properties.relayBatchSize())
                .query(Long.class)
                .list();
        if (ids.isEmpty()) {
            return 0;
        }
        queue.sendAll(ids.stream().map(id -> json.writeValueAsString(new NotificationMessage(id))).toList());
        jdbc.sql("UPDATE notification SET queued_at = :now WHERE id IN (:ids)")
                .param("now", now.atOffset(ZoneOffset.UTC))
                .param("ids", ids)
                .update();
        return ids.size();
    }
}
