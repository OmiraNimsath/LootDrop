package com.omiranimsath.lootdrop.check;

import com.omiranimsath.lootdrop.check.PriceCheckRecorder.TrackerToCheck;
import com.omiranimsath.lootdrop.queue.MessageHandler;
import com.omiranimsath.lootdrop.store.GameStoreClient;
import com.omiranimsath.lootdrop.store.GameStoreUnavailableException;
import com.omiranimsath.lootdrop.store.PriceLookup;
import com.omiranimsath.lootdrop.store.Store;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Handles messages from the price-checks queue: fetches the current prices of a batch of
 * trackers from the store and records them.
 */
@Component
@Profile("worker")
public class PriceCheckWorker implements MessageHandler {

    private static final Logger log = LoggerFactory.getLogger(PriceCheckWorker.class);

    private final PriceCheckRecorder recorder;
    private final Map<Store, GameStoreClient> stores = new EnumMap<>(Store.class);
    private final JsonMapper json;
    private final Counter checks;
    private final Counter failures;

    public PriceCheckWorker(PriceCheckRecorder recorder, List<GameStoreClient> stores, JsonMapper json, MeterRegistry meters) {
        this.recorder = recorder;
        stores.forEach(store -> this.stores.put(store.store(), store));
        this.json = json;
        // The CloudWatch alarm for a high failure rate divides the second by the first.
        this.checks = Counter.builder("lootdrop.checks")
                .description("Price checks of one game, whether or not the store answered")
                .register(meters);
        this.failures = Counter.builder("lootdrop.check.failures")
                .description("Price checks that failed because the store could not be reached")
                .register(meters);
    }

    @Override
    public void handle(String body) {
        check(json.readValue(body, PriceCheckMessage.class));
    }

    public void check(PriceCheckMessage message) {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        Map<Store, List<TrackerToCheck>> byStore = recorder.prepare(message.trackerIds(), now).stream()
                .collect(Collectors.groupingBy(TrackerToCheck::store, () -> new EnumMap<>(Store.class), Collectors.toList()));
        byStore.forEach((store, trackers) -> check(stores.get(store), trackers, message.countryCode(), now));
    }

    private void check(GameStoreClient store, List<TrackerToCheck> trackers, String countryCode, Instant now) {
        Map<String, PriceLookup> prices;
        try {
            prices = store.fetchPrices(trackers.stream().map(TrackerToCheck::storeGameId).toList(), countryCode);
        } catch (GameStoreUnavailableException e) {
            // Not rethrown: the trackers retry on their own schedule, with a growing delay.
            log.warn("{} unavailable; {} price checks in {} will be retried", store.store(), trackers.size(), countryCode, e);
            trackers.forEach(tracker -> recorder.recordFailure(tracker.trackerId(), now));
            checks.increment(trackers.size());
            failures.increment(trackers.size());
            return;
        }
        for (TrackerToCheck tracker : trackers) {
            recorder.recordResult(tracker.trackerId(), prices.getOrDefault(tracker.storeGameId(), new PriceLookup.NotFound()), now);
        }
        checks.increment(trackers.size());
        refreshStaleDetails(store, trackers, countryCode, now);
    }

    /** Release status and names change rarely and need a full request per game, so at most daily. */
    private void refreshStaleDetails(GameStoreClient store, List<TrackerToCheck> trackers, String countryCode, Instant now) {
        trackers.stream()
                .filter(TrackerToCheck::detailsStale)
                .collect(Collectors.toMap(TrackerToCheck::gameId, TrackerToCheck::storeGameId, (first, same) -> first))
                .forEach((gameId, storeGameId) -> {
                    try {
                        store.fetchDetails(storeGameId, countryCode)
                                .ifPresent(details -> recorder.refreshDetails(gameId, details, now));
                    } catch (GameStoreUnavailableException e) {
                        log.warn("Could not refresh details of {} {}; will try at the next check", store.store(), storeGameId, e);
                    }
                });
    }
}
