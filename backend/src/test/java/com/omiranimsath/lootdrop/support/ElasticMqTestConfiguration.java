package com.omiranimsath.lootdrop.support;

import java.nio.file.Path;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.MountableFile;

/**
 * An ElasticMQ container (an SQS emulator) for tests of the worker, with the same queues as
 * local development: they come from local/elasticmq.conf. Spring starts and stops the container
 * with the application context.
 */
@TestConfiguration(proxyBeanMethods = false)
public class ElasticMqTestConfiguration {

    private static final int SQS_PORT = 9324;

    @Bean
    public GenericContainer<?> elasticMq() {
        return new GenericContainer<>("softwaremill/elasticmq-native:1.7.1")
                .withExposedPorts(SQS_PORT)
                // Tests run from backend/, so the shared config is one level up.
                .withCopyFileToContainer(MountableFile.forHostPath(Path.of("../local/elasticmq.conf")), "/opt/elasticmq.conf");
    }

    @Bean
    public DynamicPropertyRegistrar elasticMqEndpoint(GenericContainer<?> elasticMq) {
        return registry -> registry.add("lootdrop.aws.endpoint",
                () -> "http://" + elasticMq.getHost() + ":" + elasticMq.getMappedPort(SQS_PORT));
    }
}
