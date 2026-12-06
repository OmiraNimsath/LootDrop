package com.omiranimsath.lootdrop.alert;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * One alert on one channel: a row of the outbox. Rows are created with an INSERT that skips
 * duplicates (see {@link NotificationRepository#insertIfAbsent}); this entity reads and updates them.
 */
@Entity
@Table(name = "notification")
public class Notification {

    @Id
    private Long id;

    @Column(updatable = false)
    private long userId;

    @Column(updatable = false)
    private @Nullable Long watchId;

    @Enumerated(EnumType.STRING)
    @Column(updatable = false)
    private NotificationType type;

    @Enumerated(EnumType.STRING)
    @Column(updatable = false)
    private NotificationChannel channel;

    // jsonb in the database. Written only by the insert, so Hibernate never sends it as text.
    @Column(columnDefinition = "jsonb", insertable = false, updatable = false)
    private String payload;

    @Enumerated(EnumType.STRING)
    private NotificationStatus status;

    private int attempts;

    private @Nullable String lastError;

    // The event that caused the alert; the rows of one alert (one per channel) share it.
    @Column(updatable = false)
    private String eventKey;

    @Column(updatable = false)
    private Instant createdAt;

    private @Nullable Instant sentAt;

    protected Notification() {
    }

    public void markSent(Instant now) {
        this.status = NotificationStatus.SENT;
        this.sentAt = now;
        this.attempts++;
        this.lastError = null;
    }

    /**
     * Records a failed try.
     *
     * @param permanent true if trying again can't help, for example a deleted Discord webhook
     * @return true if it will be tried again, false if it is given up (FAILED)
     */
    public boolean recordFailure(String error, boolean permanent, int maxAttempts) {
        this.attempts++;
        this.lastError = error.length() > 500 ? error.substring(0, 500) : error;
        if (permanent || attempts >= maxAttempts) {
            this.status = NotificationStatus.FAILED;
            return false;
        }
        return true;
    }

    public Long getId() {
        return id;
    }

    public long getUserId() {
        return userId;
    }

    public @Nullable Long getWatchId() {
        return watchId;
    }

    public NotificationType getType() {
        return type;
    }

    public NotificationChannel getChannel() {
        return channel;
    }

    public String getPayload() {
        return payload;
    }

    public NotificationStatus getStatus() {
        return status;
    }

    public int getAttempts() {
        return attempts;
    }

    public @Nullable String getLastError() {
        return lastError;
    }

    public String getEventKey() {
        return eventKey;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public @Nullable Instant getSentAt() {
        return sentAt;
    }
}
