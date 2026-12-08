package com.omiranimsath.lootdrop.check;

import com.omiranimsath.lootdrop.queue.AwsProperties;
import com.omiranimsath.lootdrop.queue.QueueListener;
import com.omiranimsath.lootdrop.queue.SqsQueue;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import software.amazon.awssdk.services.sqs.SqsClient;

/** The price-checks queue and the listener that feeds it to {@link PriceCheckWorker}. */
@Configuration(proxyBeanMethods = false)
@Profile("worker")
class PriceCheckQueueConfig {

    @Bean
    SqsQueue priceCheckQueue(SqsClient sqs, AwsProperties aws) {
        return new SqsQueue(sqs, aws.queues().priceChecks());
    }

    @Bean
    QueueListener priceCheckListener(@Qualifier("priceCheckQueue") SqsQueue queue, PriceCheckWorker worker,
            AwsProperties aws) {
        return new QueueListener(queue, worker, aws.queues().retryDelay());
    }
}
