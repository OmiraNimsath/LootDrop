package com.omiranimsath.lootdrop.worker;

import javax.sql.DataSource;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.provider.jdbctemplate.JdbcTemplateLockProvider;
import net.javacrumbs.shedlock.spring.annotation.EnableSchedulerLock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Turns on scheduled jobs, only in the "worker" profile. The same image runs as the API
 * (profile "api") and as the worker (profile "worker"), each as its own ECS service.
 *
 * <p>Several worker tasks may run at once. ShedLock makes each scheduled job run on only one of
 * them at a time: before running, a worker takes a lock row in the shedlock table (V6), and
 * the others skip that run. The lock times come from the database clock, so workers whose
 * clocks differ still agree.
 */
@Configuration(proxyBeanMethods = false)
@Profile("worker")
@EnableScheduling
@EnableSchedulerLock(defaultLockAtMostFor = "PT10M")
class WorkerConfig {

    @Bean
    LockProvider lockProvider(DataSource dataSource) {
        return new JdbcTemplateLockProvider(JdbcTemplateLockProvider.Configuration.builder()
                .withJdbcTemplate(new JdbcTemplate(dataSource))
                .usingDbTime()
                .build());
    }
}
