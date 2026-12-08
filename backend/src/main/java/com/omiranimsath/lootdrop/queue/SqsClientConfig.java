package com.omiranimsath.lootdrop.queue;

import java.time.Duration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sqs.SqsClient;

/** The SQS client. Only the worker uses queues, so the API process doesn't create one. */
@Configuration(proxyBeanMethods = false)
@Profile("worker")
class SqsClientConfig {

    @Bean(destroyMethod = "close")
    SqsClient sqsClient(AwsProperties aws) {
        var builder = SqsClient.builder()
                .region(Region.of(aws.region()))
                // Longer than the 20-second long poll, so a receive that waits for messages isn't cut off.
                .httpClientBuilder(UrlConnectionHttpClient.builder()
                        .connectionTimeout(Duration.ofSeconds(5))
                        .socketTimeout(Duration.ofSeconds(30)));
        if (aws.endpoint() != null) {
            // A local emulator accepts any credentials. On AWS the default chain is used instead:
            // the ECS task role, with no keys stored anywhere.
            builder.endpointOverride(aws.endpoint())
                    .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("local", "local")));
        }
        return builder.build();
    }
}
