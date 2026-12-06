package com.omiranimsath.lootdrop.alert;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    /**
     * Adds an alert to the outbox unless this event already has one on this channel, so
     * recording the same event twice (a redelivered message) can't create a second alert.
     *
     * @return 1 if added, 0 if it already existed
     */
    @Modifying
    @Query(value = """
            INSERT INTO notification (user_id, watch_id, type, channel, payload, status, event_key, created_at)
            VALUES (:userId, :watchId, :type, :channel, CAST(:payload AS jsonb), 'PENDING', :eventKey, :createdAt)
            ON CONFLICT (event_key, channel) DO NOTHING""", nativeQuery = true)
    int insertIfAbsent(long userId, @Nullable Long watchId, String type, String channel, String payload,
            String eventKey, Instant createdAt);

    /** The notification, locked until the transaction ends, so two senders can't send it at once. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Notification> findWithLockById(long id);

    /** A user's notifications, newest first. */
    Page<Notification> findByUserIdOrderByCreatedAtDescIdDesc(long userId, Pageable page);

    /**
     * One page of a user's alerts, newest first, as event keys: an alert sent by email and to
     * Discord is two rows but one entry in the feed.
     */
    @Query(value = """
            SELECT n.eventKey FROM Notification n WHERE n.userId = :userId
            GROUP BY n.eventKey
            ORDER BY max(n.createdAt) DESC, max(n.id) DESC""",
            countQuery = "SELECT count(DISTINCT n.eventKey) FROM Notification n WHERE n.userId = :userId")
    Page<String> findEventKeys(long userId, Pageable page);

    List<Notification> findByUserIdAndEventKeyIn(long userId, Collection<String> eventKeys);
}
