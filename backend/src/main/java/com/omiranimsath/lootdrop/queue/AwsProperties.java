package com.omiranimsath.lootdrop.queue;

import java.net.URI;
import java.time.Duration;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * AWS settings, bound from {@code lootdrop.aws}.
 *
 * @param region   the AWS region, for example ap-south-1 (Mumbai)
 * @param endpoint set only to use a local SQS emulator (ElasticMQ); on AWS the SDK finds the
 *                 real endpoints. Environment variable LOOTDROP_AWS_ENDPOINT.
 * @param queues   queue names; each environment on AWS has its own
 */
@ConfigurationProperties("lootdrop.aws")
public record AwsProperties(String region, @Nullable URI endpoint, Queues queues) {

    /**
     * @param retryDelay how long a message that failed waits before it is delivered again. After
     *                   the queue's maximum number of deliveries it goes to the dead-letter queue.
     */
    public record Queues(String priceChecks, String notifications, Duration retryDelay) {
    }
}
