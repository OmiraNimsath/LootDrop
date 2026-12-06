package com.omiranimsath.lootdrop.alert;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/** The alerts a user was sent, for the alerts page. */
@Service
public class AlertFeedService {

    /**
     * One alert, with what happened on each channel.
     *
     * @param id the ID of its first notification row; stable, for list keys in the frontend
     */
    public record AlertEvent(long id, NotificationType type, AlertPayload payload, AlertMessage message,
            Instant createdAt, List<Delivery> deliveries) {
    }

    /** What happened on one channel. The technical error stays in the database and the log. */
    public record Delivery(NotificationChannel channel, NotificationStatus status, int attempts,
            @Nullable Instant sentAt) {
    }

    private final NotificationRepository notifications;
    private final AlertMessages messages;
    private final JsonMapper json;

    public AlertFeedService(NotificationRepository notifications, AlertMessages messages, JsonMapper json) {
        this.notifications = notifications;
        this.messages = messages;
        this.json = json;
    }

    /** One page of the user's alerts, newest first. Two queries per page, whatever its size. */
    @Transactional(readOnly = true)
    public Page<AlertEvent> feed(long userId, int page, int size) {
        return feed(userId, null, page, size);
    }

    /**
     * Like {@link #feed(long, int, int)}, optionally for one watch only.
     *
     * @param watchId only this watch's alerts; null for all. Another user's watch simply has none.
     */
    @Transactional(readOnly = true)
    public Page<AlertEvent> feed(long userId, @Nullable Long watchId, int page, int size) {
        PageRequest request = PageRequest.of(page, size);
        Page<String> keys = watchId == null ? notifications.findEventKeys(userId, request)
                : notifications.findEventKeysForWatch(userId, watchId, request);
        if (keys.isEmpty()) {
            return new PageImpl<>(List.of(), keys.getPageable(), keys.getTotalElements());
        }
        Map<String, List<Notification>> rows = notifications.findByUserIdAndEventKeyIn(userId, keys.getContent())
                .stream()
                .collect(Collectors.groupingBy(Notification::getEventKey));
        List<AlertEvent> events = new ArrayList<>(keys.getNumberOfElements());
        for (String key : keys.getContent()) {
            events.add(toEvent(rows.get(key)));
        }
        return new PageImpl<>(events, keys.getPageable(), keys.getTotalElements());
    }

    private AlertEvent toEvent(List<Notification> rows) {
        rows.sort(Comparator.comparing(Notification::getId));
        Notification first = rows.getFirst();
        AlertPayload payload = json.readValue(first.getPayload(), AlertPayload.class);
        List<Delivery> deliveries = rows.stream()
                .map(row -> new Delivery(row.getChannel(), row.getStatus(), row.getAttempts(), row.getSentAt()))
                .toList();
        return new AlertEvent(first.getId(), first.getType(), payload, messages.write(first.getType(), payload),
                first.getCreatedAt(), deliveries);
    }
}
