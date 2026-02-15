package com.aiven.scheduler.worker

import com.aiven.scheduler.config.PollerConfig
import org.springframework.stereotype.Component
import java.time.Duration
import kotlin.math.pow
import kotlin.random.Random

@Component
class RetryPolicy(private val config: PollerConfig) {

    fun nextDelay(attempt: Int): Duration {
        val exponentialMs = config.retryBaseDelay.toMillis() * 2.0.pow((attempt - 1).toDouble())
        val cappedMs = minOf(exponentialMs.toLong(), config.retryMaxDelay.toMillis())

        // Add 20% jitter to prevent thundering herd
        val jitterRange = (cappedMs * 0.2).toLong()
        val jitter = if (jitterRange > 0) Random.nextLong(-jitterRange, jitterRange) else 0

        return Duration.ofMillis(maxOf(cappedMs + jitter, 100))
    }
}
