package com.omiranimsath.lootdrop.alert;

import com.omiranimsath.lootdrop.queue.MessageHandler;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Handles messages from the notifications queue. */
@Component
@Profile("worker")
public class NotificationWorker implements MessageHandler {

    private final NotificationDelivery delivery;
    private final JsonMapper json;

    public NotificationWorker(NotificationDelivery delivery, JsonMapper json) {
        this.delivery = delivery;
        this.json = json;
    }

    @Override
    public void handle(String body) {
        long id = json.readValue(body, NotificationMessage.class).notificationId();
        if (!delivery.deliver(id)) {
            // The failure is already recorded on the row. Throwing makes the queue deliver the
            // message again after the retry delay.
            throw new IllegalStateException("Notification " + id + " failed; it will be retried");
        }
    }
}
