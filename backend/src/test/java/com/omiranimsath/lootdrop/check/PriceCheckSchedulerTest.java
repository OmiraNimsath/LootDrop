package com.omiranimsath.lootdrop.check;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.omiranimsath.lootdrop.price.PriceProperties;
import com.omiranimsath.lootdrop.queue.SqsQueue;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class PriceCheckSchedulerTest {

    private final PriceProperties properties = new PriceProperties(Duration.ofHours(6), Duration.ofMinutes(15), 1000,
            2, Duration.ofMinutes(15), Duration.ofDays(1));
    private final PriceCheckScheduler scheduler = new PriceCheckScheduler(mock(PriceCheckPlanner.class),
            mock(SqsQueue.class), properties, JsonMapper.builder().build());

    @Test
    void groupsTrackersByCountryInBatchesOfTheConfiguredSize() {
        List<PriceCheckMessage> messages = scheduler.toMessages(List.of(
                new DueTracker(1, "LK"), new DueTracker(2, "US"), new DueTracker(3, "LK"), new DueTracker(4, "LK")));

        assertThat(messages).containsExactly(
                new PriceCheckMessage("LK", List.of(1L, 3L)),
                new PriceCheckMessage("LK", List.of(4L)),
                new PriceCheckMessage("US", List.of(2L)));
    }

    @Test
    void retryDelaysDoubleUpToTheCheckInterval() {
        assertThat(properties.retryDelay(1)).isEqualTo(Duration.ofMinutes(15));
        assertThat(properties.retryDelay(2)).isEqualTo(Duration.ofMinutes(30));
        assertThat(properties.retryDelay(4)).isEqualTo(Duration.ofHours(2));
        assertThat(properties.retryDelay(10)).isEqualTo(Duration.ofHours(6));
        assertThat(properties.retryDelay(1_000)).isEqualTo(Duration.ofHours(6));
    }
}
