package com.omiranimsath.lootdrop;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * The deploy pipeline runs the image once with the "migrate" profile before it updates the
 * services. Flyway applies any new migrations while the application starts, and Hibernate checks
 * the new entities against the result; this then stops the process with exit code 0. If either
 * fails, startup fails, the process exits with an error, and the pipeline stops before the
 * services get the new version.
 *
 * <p>The profile runs no worker jobs or queue consumers (those need the "worker" profile), and
 * listens on a random port that nothing calls (application-migrate.yml).
 */
@Component
@Profile("migrate")
class MigrateAndExit implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(MigrateAndExit.class);

    private final ConfigurableApplicationContext context;

    MigrateAndExit(ConfigurableApplicationContext context) {
        this.context = context;
    }

    @Override
    public void run(ApplicationArguments args) {
        log.info("Database migrations are up to date; exiting");
        System.exit(SpringApplication.exit(context, () -> 0));
    }
}
