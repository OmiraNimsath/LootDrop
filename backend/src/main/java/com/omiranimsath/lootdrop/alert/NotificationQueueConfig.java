package com.omiranimsath.lootdrop.alert;

import com.omiranimsath.lootdrop.queue.AwsProperties;
import com.omiranimsath.lootdrop.queue.QueueListener;
import com.omiranimsath.lootdrop.queue.SqsQueue;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import software.amazon.awssdk.services.sqs.SqsClient;

/** The notifications queue and the listener that feeds it to {@link NotificationWorker}. */
@Configuration(proxyBeanMethods = false)
@Profile("worker")
class NotificationQueueConfig {

    @Bean
    SqsQueue notificationQueue(SqsClient sqs, AwsProperties aws) {
        return new SqsQueue(sqs, aws.queues().notifications());
    }

    @Bean
    QueueListener notificationListener(@Qualifier("notificationQueue") SqsQueue queue, NotificationWorker worker,
            AwsProperties aws) {
        return new QueueListener(queue, worker, aws.queues().retryDelay());
    }
}
