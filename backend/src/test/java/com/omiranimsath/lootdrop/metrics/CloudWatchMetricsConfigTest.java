package com.omiranimsath.lootdrop.metrics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.micrometer.cloudwatch2.CloudWatchMeterRegistry;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import software.amazon.awssdk.services.cloudwatch.CloudWatchAsyncClient;
import software.amazon.awssdk.services.cloudwatch.model.MetricDatum;
import software.amazon.awssdk.services.cloudwatch.model.PutMetricDataRequest;
import software.amazon.awssdk.services.cloudwatch.model.PutMetricDataResponse;

class CloudWatchMetricsConfigTest {

    @Test
    void isOffUnlessTurnedOn() {
        new ApplicationContextRunner()
                .withUserConfiguration(CloudWatchMetricsConfig.class)
                .run(context -> assertThat(context).doesNotHaveBean(CloudWatchMeterRegistry.class));
    }

    /**
     * The alarms and the dashboard (infra/modules/monitoring) read these exact names from this
     * namespace, so a change here would quietly leave them without data.
     */
    @Test
    void sendsOnlyLootDropsOwnMetricsToTheEnvironmentsNamespace() {
        CloudWatchAsyncClient cloudWatch = mock(CloudWatchAsyncClient.class);
        when(cloudWatch.putMetricData(any(PutMetricDataRequest.class)))
                .thenReturn(CompletableFuture.completedFuture(PutMetricDataResponse.builder().build()));
        CloudWatchMeterRegistry registry = new CloudWatchMetricsConfig().cloudWatchMeterRegistry(
                new CloudWatchMetricsProperties(true, "LootDrop/staging", Duration.ofMinutes(1)), cloudWatch);

        registry.counter("lootdrop.checks").increment(3);
        registry.counter("lootdrop.alerts.sent", "channel", "EMAIL").increment();
        registry.counter("http.server.requests").increment(); // one of the hundreds Spring records
        registry.gauge("jvm.threads.live", 42);
        registry.close(); // sends what was counted since the last send, as it does when a task stops

        ArgumentCaptor<PutMetricDataRequest> sent = ArgumentCaptor.forClass(PutMetricDataRequest.class);
        verify(cloudWatch, atLeastOnce()).putMetricData(sent.capture());
        List<PutMetricDataRequest> requests = sent.getAllValues();
        assertThat(requests).extracting(PutMetricDataRequest::namespace).containsOnly("LootDrop/staging");
        List<MetricDatum> data = requests.stream().flatMap(request -> request.metricData().stream()).toList();
        assertThat(data).extracting(MetricDatum::metricName)
                .containsExactlyInAnyOrder("lootdrop.checks.count", "lootdrop.alerts.sent.count");
        assertThat(data).filteredOn(datum -> datum.metricName().equals("lootdrop.checks.count"))
                .extracting(MetricDatum::value).containsExactly(3.0);
        assertThat(data).filteredOn(datum -> datum.metricName().equals("lootdrop.alerts.sent.count"))
                .flatExtracting(MetricDatum::dimensions)
                .anySatisfy(dimension -> {
                    assertThat(dimension.name()).isEqualTo("channel");
                    assertThat(dimension.value()).isEqualTo("EMAIL");
                });
    }
}
