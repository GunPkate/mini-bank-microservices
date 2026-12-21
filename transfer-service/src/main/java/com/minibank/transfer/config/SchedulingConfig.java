package com.minibank.transfer.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Turns on @Scheduled jobs (outbox relay). Tests that drive the relay by hand set outbox.relay.scheduling=false. */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "outbox.relay.scheduling", havingValue = "true", matchIfMissing = true)
public class SchedulingConfig {
}
