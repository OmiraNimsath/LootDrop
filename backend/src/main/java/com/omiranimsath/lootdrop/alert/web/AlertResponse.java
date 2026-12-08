package com.omiranimsath.lootdrop.alert.web;

import com.omiranimsath.lootdrop.alert.AlertFeedService.AlertEvent;
import com.omiranimsath.lootdrop.alert.AlertFeedService.Delivery;
import com.omiranimsath.lootdrop.alert.AlertMessage.Detail;
import com.omiranimsath.lootdrop.alert.NotificationStatus;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * One alert in the feed.
 *
 * @param details    the facts as label and value, such as "Was" and "USD 24.99", already formatted
 * @param gameId     LootDrop's game ID, for a link to the game page; null for Epic games
 * @param link       the LootDrop game page, or the store page
 * @param deliveries what happened on each channel (email, Discord)
 */
public record AlertResponse(
        long id,
        String type,
        String title,
        String text,
        List<Detail> details,
        @Nullable Long gameId,
        String gameName,
        @Nullable String imageUrl,
        @Nullable String storeUrl,
        @Nullable String link,
        Instant createdAt,
        List<DeliveryResponse> deliveries) {

    /**
     * @param status  PENDING (not sent yet, or being retried), SENT or FAILED (given up)
     * @param problem what went wrong, in words for the user; null if nothing did
     */
    public record DeliveryResponse(String channel, String status, int attempts, @Nullable Instant sentAt,
            @Nullable String problem) {

        static DeliveryResponse from(Delivery delivery) {
            return new DeliveryResponse(delivery.channel().name(), delivery.status().name(), delivery.attempts(),
                    delivery.sentAt(), problem(delivery));
        }

        private static @Nullable String problem(Delivery delivery) {
            boolean email = delivery.channel().name().equals("EMAIL");
            if (delivery.status() == NotificationStatus.FAILED) {
                return email ? "The email could not be delivered."
                        : "The Discord post could not be delivered. Check your webhook in settings.";
            }
            if (delivery.status() == NotificationStatus.PENDING && delivery.attempts() > 0) {
                return "Sending failed; trying again.";
            }
            return null;
        }
    }

    static AlertResponse from(AlertEvent event) {
        return new AlertResponse(event.id(), event.type().name(), event.message().title(), event.message().text(),
                event.message().details(),
                event.payload().gameId(), event.payload().gameName(), event.payload().imageUrl(),
                event.payload().storeUrl(), event.message().link(), event.createdAt(),
                event.deliveries().stream().map(DeliveryResponse::from).toList());
    }
}
