package com.omiranimsath.lootdrop.epic;

import com.omiranimsath.lootdrop.epic.EpicSyncService.SyncResult;
import com.omiranimsath.lootdrop.store.GameStoreUnavailableException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Reads Epic's free games feed every 3 hours, on one worker at a time (ShedLock). Free games
 * change about once a week, so 3 hours means an alert arrives at most 3 hours late, with only
 * 8 requests a day.
 */
@Component
@Profile("worker")
public class EpicSyncJob {

    private static final Logger log = LoggerFactory.getLogger(EpicSyncJob.class);

    private final EpicStoreClient epic;
    private final EpicSyncService sync;

    public EpicSyncJob(EpicStoreClient epic, EpicSyncService sync) {
        this.epic = epic;
        this.sync = sync;
    }

    @Scheduled(fixedDelayString = "${lootdrop.epic.sync-delay}",
            initialDelayString = "${lootdrop.epic.sync-initial-delay:30s}")
    @SchedulerLock(name = "epic-free-games-sync", lockAtMostFor = "PT10M")
    public void run() {
        // PostgreSQL keeps microseconds; the same value marks and then finds this read's rows.
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        EpicFeed feed;
        try {
            feed = epic.fetchFreeGames(now);
        } catch (GameStoreUnavailableException e) {
            // The page keeps showing the last read; the next run tries again.
            log.warn("Could not read Epic's free games feed; trying again at the next run", e);
            return;
        }
        SyncResult result = sync.sync(feed, now);
        log.info("Epic free games: {} free now, {} coming next; {} newly announced ({} notifications)",
                result.freeNow(), result.comingNext(), result.announced(), result.notifications());
    }
}
