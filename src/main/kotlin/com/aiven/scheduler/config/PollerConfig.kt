package com.aiven.scheduler.config

import org.springframework.boot.context.properties.ConfigurationProperties
import java.time.Duration

@ConfigurationProperties(prefix = "scheduler.poller")
data class PollerConfig(
    val batchSize: Int = 20,
    val maxConcurrency: Int = 10,
    val minInterval: Duration = Duration.ofMillis(100),
    val maxInterval: Duration = Duration.ofSeconds(5),
    val jobExecutionTimeout: Duration = Duration.ofMinutes(4),
    val staleTimeout: Duration = Duration.ofMinutes(5),
    val staleCheckInterval: Duration = Duration.ofSeconds(60),
    val retryBaseDelay: Duration = Duration.ofSeconds(1),
    val retryMaxDelay: Duration = Duration.ofMinutes(5),
) {
    init {
        require(jobExecutionTimeout < staleTimeout) {
            "jobExecutionTimeout (${jobExecutionTimeout}) must be less than staleTimeout (${staleTimeout})"
        }
    }
}
