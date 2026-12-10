package com.omiranimsath.lootdrop.epic;

import com.omiranimsath.lootdrop.alert.AlertPayload;
import com.omiranimsath.lootdrop.alert.AlertService;
import com.omiranimsath.lootdrop.store.Price;
import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Saves what Epic's feed says, and announces each newly free game once. */
@Service
public class EpicSyncService {

    /** What one sync did, for the log. */
    public record SyncResult(int freeNow, int comingNext, int announced, int notifications) {
    }

    private final EpicFreeGameRepository games;
    private final AlertService alerts;
    private final EpicProperties properties;

    public EpicSyncService(EpicFreeGameRepository games, AlertService alerts, EpicProperties properties) {
        this.games = games;
        this.alerts = alerts;
        this.properties = properties;
    }

    /**
     * Saves every promotion in the feed, then announces the free-now games that weren't
     * announced before. The alerts go into the outbox in this transaction, together with
     * announced_at, so a game is announced exactly once even if this runs again.
     *
     * @param seenAt when the feed was read; marks the rows of this read
     */
    @Transactional
    public SyncResult sync(EpicFeed feed, Instant seenAt) {
        Stream.concat(feed.freeNow().stream(), feed.comingNext().stream()).forEach(promotion -> games.save(promotion, seenAt));
        int announced = 0;
        int notifications = 0;
        for (EpicFreeGame game : games.lockUnannounced(seenAt, seenAt)) {
            if (game.isTeaser()) {
                // Left unmarked: Epic reveals the game by renaming this same offer, and the
                // first read that sees the real game announces it.
                continue;
            }
            notifications += alerts.enqueueEpicFreeGame(payload(game), "epic:" + game.id(), seenAt);
            announced++;
            games.markAnnounced(game.id(), seenAt);
        }
        return new SyncResult(feed.freeNow().size(), feed.comingNext().size(), announced, notifications);
    }

    /** What the alert says. The price is the normal one, now 100% off. */
    private AlertPayload payload(EpicFreeGame game) {
        Price price = game.normalPriceMinor() == null || game.currency() == null ? null
                : new Price(game.currency(), game.normalPriceMinor(), 0, 100);
        return new AlertPayload(null, game.title(), game.storeUrl(), game.imageUrl(), properties.country(), price, null,
                null, null, game.endsAt());
    }

    /** Promotions that haven't ended, from the latest read, for the free games page. */
    @Transactional(readOnly = true)
    public List<EpicFreeGame> current(Instant now) {
        return games.findCurrent(now);
    }

    /** When the feed was last read successfully; null if never. */
    @Transactional(readOnly = true)
    public @Nullable Instant lastRead() {
        return games.lastSeenAt();
    }
}
