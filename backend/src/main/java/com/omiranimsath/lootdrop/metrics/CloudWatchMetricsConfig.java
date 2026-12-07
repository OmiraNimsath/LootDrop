package com.omiranimsath.lootdrop.metrics;

import com.omiranimsath.lootdrop.queue.AwsProperties;
import io.micrometer.cloudwatch2.CloudWatchConfig;
import io.micrometer.cloudwatch2.CloudWatchMeterRegistry;
import io.micrometer.core.instrument.Clock;
import io.micrometer.core.instrument.config.MeterFilter;
import java.time.Duration;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.cloudwatch.CloudWatchAsyncClient;

/**
 * Sends LootDrop's own metrics to CloudWatch, where the alarms and the dashboard read them.
 *
 * <p>The code counts things through Micrometer ({@code lootdrop.checks}, {@code lootdrop.alerts.sent}
 * and so on) without knowing where the numbers go. Locally they are only counted in memory (tests
 * read them there); on AWS this registry sends them to CloudWatch every minute.
 *
 * <p>Only metrics whose names start with {@code lootdrop.} are sent. Spring and the JVM record
 * hundreds more, and CloudWatch charges for each one; CPU and memory come from ECS for free.
 *
 * <p>Credentials come from the ECS task role, which may only put metrics into this namespace.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnBooleanProperty("lootdrop.metrics.cloudwatch.enabled")
class CloudWatchMetricsConfig {

    @Bean(destroyMethod = "close")
    CloudWatchAsyncClient cloudWatchClient(AwsProperties aws) {
        return CloudWatchAsyncClient.builder().region(Region.of(aws.region())).build();
    }

    @Bean
    CloudWatchMeterRegistry cloudWatchMeterRegistry(CloudWatchMetricsProperties properties, CloudWatchAsyncClient client) {
        CloudWatchConfig config = new CloudWatchConfig() {
            @Override
            public @Nullable String get(String key) {
                return null; // everything else keeps Micrometer's defaults
            }

            @Override
            public String namespace() {
                return properties.namespace();
            }

            @Override
            public Duration step() {
                return properties.step();
            }
        };
        CloudWatchMeterRegistry registry = new CloudWatchMeterRegistry(config, Clock.SYSTEM, client);
        // Added before any meter is registered, so the filter sees every one.
        registry.config().meterFilter(MeterFilter.denyUnless(id -> id.getName().startsWith("lootdrop.")));
        return registry;
    }
}
