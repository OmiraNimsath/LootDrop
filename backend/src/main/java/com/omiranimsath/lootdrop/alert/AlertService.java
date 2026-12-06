package com.omiranimsath.lootdrop.alert;

import com.omiranimsath.lootdrop.account.AppUser;
import com.omiranimsath.lootdrop.account.AppUserRepository;
import com.omiranimsath.lootdrop.game.Game;
import com.omiranimsath.lootdrop.price.PriceSnapshot;
import com.omiranimsath.lootdrop.price.PriceSnapshotRepository;
import com.omiranimsath.lootdrop.price.PriceTracker;
import com.omiranimsath.lootdrop.store.Price;
import com.omiranimsath.lootdrop.watch.MarketState;
import com.omiranimsath.lootdrop.watch.Watch;
import com.omiranimsath.lootdrop.watch.WatchAlert;
import com.omiranimsath.lootdrop.watch.WatchRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * Decides which alerts a change causes, and adds them to the outbox (the notification table).
 * Nothing is sent here: the outbox rows commit in the same transaction as the change that caused
 * them, so either both are saved or neither is. {@link OutboxRelay} takes it from there.
 */
@Service
public class AlertService {

    private final WatchRepository watches;
    private final AppUserRepository users;
    private final NotificationRepository notifications;
    private final PriceSnapshotRepository snapshots;
    private final JsonMapper json;

    public AlertService(WatchRepository watches, AppUserRepository users, NotificationRepository notifications,
            PriceSnapshotRepository snapshots, JsonMapper json) {
        this.watches = watches;
        this.users = users;
        this.notifications = notifications;
        this.snapshots = snapshots;
        this.json = json;
    }

    /**
     * Evaluates everyone's rules on this tracker against its current price and game status. The
     * caller's transaction must hold the tracker's lock: watches are only changed under that
     * lock, so a user editing their rules and this evaluation can't overwrite each other.
     *
     * @param event what changed, part of the event key; for example "check:1765000000000"
     * @return the number of notifications added
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public int evaluateWatches(PriceTracker tracker, String event, Instant now) {
        MarketState state = MarketState.of(tracker);
        int added = 0;
        @Nullable Price lowest = null;
        boolean lowestLoaded = false;
        for (Watch watch : watches.findByTracker(tracker)) {
            Optional<WatchAlert> alert = watch.evaluate(state);
            if (alert.isEmpty()) {
                continue;
            }
            AppUser user = users.findById(watch.getUserId()).orElse(null);
            if (user == null) {
                continue; // the account is being deleted right now
            }
            NotificationType type = type(alert.get());
            if (!lowestLoaded) {
                lowest = lowestPrice(tracker, state.price());
                lowestLoaded = true;
            }
            Game game = tracker.getGame();
            AlertPayload payload = new AlertPayload(game.getId(), game.getName(), game.getStoreUrl(),
                    game.getHeaderImageUrl(), tracker.getCountryCode(), state.price(), lowest,
                    watch.getRules().targetPriceMinor(), watch.getTargetCurrency(), null);
            added += enqueue(user, watch.getId(), type, payload, "watch:" + watch.getId() + ":" + type + ":" + event, now);
        }
        return added;
    }

    /**
     * Adds one alert to the outbox, once per channel the user has turned on: email if email
     * alerts are on, Discord if a webhook is saved. A user with neither gets no rows.
     *
     * @param eventKey identifies the event; recording the same event twice adds nothing the second time
     * @return the number of notifications added
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public int enqueue(AppUser user, @Nullable Long watchId, NotificationType type, AlertPayload payload,
            String eventKey, Instant now) {
        String body = json.writeValueAsString(payload);
        int added = 0;
        for (NotificationChannel channel : channels(user)) {
            added += notifications.insertIfAbsent(Objects.requireNonNull(user.getId()), watchId, type.name(),
                    channel.name(), body, eventKey, now);
        }
        return added;
    }

    /**
     * Adds an alert for a game Epic is giving away, for every user with Epic alerts on.
     *
     * @param eventKey identifies the promotion, for example "epic:7"; each user's alert extends it
     * @return the number of notifications added
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public int enqueueEpicFreeGame(AlertPayload payload, String eventKey, Instant now) {
        return notifications.insertEpicFreeGameAlerts(json.writeValueAsString(payload), eventKey + ":user:", now);
    }

    /**
     * The lowest price recorded for this game in this region, in the currency of the current
     * price (prices in another currency can't be compared). Includes the price just recorded.
     */
    private @Nullable Price lowestPrice(PriceTracker tracker, @Nullable Price current) {
        if (current == null) {
            return null;
        }
        return snapshots.findFirstByGameAndCountryCodeAndPriceCurrencyOrderByPriceFinalMinorAscRecordedAtAsc(
                        tracker.getGame(), tracker.getCountryCode(), current.currency())
                .map(PriceSnapshot::getPrice)
                .orElse(null);
    }

    static List<NotificationChannel> channels(AppUser user) {
        List<NotificationChannel> channels = new ArrayList<>(2);
        if (user.isEmailAlerts()) {
            channels.add(NotificationChannel.EMAIL);
        }
        if (user.hasDiscordWebhook()) {
            channels.add(NotificationChannel.DISCORD);
        }
        return channels;
    }

    private static NotificationType type(WatchAlert alert) {
        return switch (alert) {
            case FREE_TO_KEEP -> NotificationType.FREE_TO_KEEP;
            case RELEASED -> NotificationType.RELEASED;
            case TARGET_REACHED -> NotificationType.TARGET_REACHED;
            case DISCOUNT_STARTED -> NotificationType.DISCOUNT_STARTED;
        };
    }
}
