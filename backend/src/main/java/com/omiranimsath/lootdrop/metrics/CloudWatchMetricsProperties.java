package com.omiranimsath.lootdrop.metrics;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Sending metrics to Amazon CloudWatch, bound from {@code lootdrop.metrics.cloudwatch.*}.
 *
 * @param enabled   off locally and in tests; on in the AWS profile
 * @param namespace where the metrics appear in CloudWatch. One per environment, such as
 *                  {@code LootDrop/production}, so staging never sets off production's alarms
 * @param step      how often the counts are sent, each time as the total for that interval
 */
@ConfigurationProperties("lootdrop.metrics.cloudwatch")
public record CloudWatchMetricsProperties(
        boolean enabled,
        @DefaultValue("LootDrop/local") String namespace,
        @DefaultValue("1m") Duration step) {
}
