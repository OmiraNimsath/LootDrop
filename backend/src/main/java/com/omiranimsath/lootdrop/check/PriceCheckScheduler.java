package com.omiranimsath.lootdrop.check;

import com.omiranimsath.lootdrop.price.PriceProperties;
import com.omiranimsath.lootdrop.queue.SqsQueue;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Every minute, claims the trackers that are due and puts them on the price-checks queue, in
 * batches of one country each. Runs on one worker at a time (ShedLock).
 */
@Component
@Profile("worker")
public class PriceCheckScheduler {

    private static final Logger log = LoggerFactory.getLogger(PriceCheckScheduler.class);

    private final PriceCheckPlanner planner;
    private final SqsQueue queue;
    private final PriceProperties properties;
    private final JsonMapper json;

    public PriceCheckScheduler(PriceCheckPlanner planner, @Qualifier("priceCheckQueue") SqsQueue queue,
            PriceProperties properties, JsonMapper json) {
        this.planner = planner;
        this.queue = queue;
        this.properties = properties;
        this.json = json;
    }

    @Scheduled(fixedDelayString = "${lootdrop.prices.schedule-delay}",
            initialDelayString = "${lootdrop.prices.schedule-initial-delay:15s}")
    @SchedulerLock(name = "price-check-scheduler", lockAtMostFor = "PT5M")
    public void queueDueChecks() {
        List<DueTracker> due = planner.claimDue(Instant.now(), properties.maxClaimsPerRun(), properties.claimLease());
        if (due.isEmpty()) {
            return;
        }
        // The claim is already committed. If sending fails, the trackers are due again when the lease ends.
        List<String> messages = toMessages(due).stream().map(json::writeValueAsString).toList();
        queue.sendAll(messages);
        log.info("Queued {} price checks in {} messages", due.size(), messages.size());
    }

    List<PriceCheckMessage> toMessages(List<DueTracker> due) {
        Map<String, List<Long>> byCountry = due.stream().collect(Collectors.groupingBy(DueTracker::countryCode,
                TreeMap::new, Collectors.mapping(DueTracker::trackerId, Collectors.toList())));
        List<PriceCheckMessage> messages = new ArrayList<>();
        byCountry.forEach((country, ids) -> {
            for (int start = 0; start < ids.size(); start += properties.trackersPerMessage()) {
                messages.add(new PriceCheckMessage(country,
                        List.copyOf(ids.subList(start, Math.min(start + properties.trackersPerMessage(), ids.size())))));
            }
        });
        return messages;
    }
}
