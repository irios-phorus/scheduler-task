package com.aiven.scheduler.worker

import com.aiven.scheduler.config.PollerConfig
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import java.time.Duration

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
internal class RetryPolicyTest {

    private val config = PollerConfig(
        retryBaseDelay = Duration.ofSeconds(1),
        retryMaxDelay = Duration.ofMinutes(5),
    )
    private val retryPolicy = RetryPolicy(config)

    @Test
    fun `first attempt delay should be approximately 1 second`() {
        val delay = retryPolicy.nextDelay(1)
        assertTrue(delay.toMillis() in 800..1200, "Expected ~1s, got ${delay.toMillis()}ms")
    }

    @Test
    fun `second attempt delay should be approximately 2 seconds`() {
        val delay = retryPolicy.nextDelay(2)
        assertTrue(delay.toMillis() in 1600..2400, "Expected ~2s, got ${delay.toMillis()}ms")
    }

    @Test
    fun `third attempt delay should be approximately 4 seconds`() {
        val delay = retryPolicy.nextDelay(3)
        assertTrue(delay.toMillis() in 3200..4800, "Expected ~4s, got ${delay.toMillis()}ms")
    }

    @Test
    fun `delay should never exceed max delay`() {
        val delay = retryPolicy.nextDelay(100)
        assertTrue(delay.toMillis() <= config.retryMaxDelay.toMillis() * 1.2,
            "Delay should not significantly exceed max delay")
    }

    @Test
    fun `delay should never be less than 100ms floor`() {
        repeat(100) {
            val delay = retryPolicy.nextDelay(1)
            assertTrue(delay.toMillis() >= 100, "Delay should be at least 100ms, got ${delay.toMillis()}ms")
        }
    }

    @Test
    fun `delays should have jitter producing different values`() {
        val delays = (1..50).map { retryPolicy.nextDelay(3).toMillis() }.toSet()
        assertTrue(delays.size > 1, "Jitter should produce varied delays, got only ${delays.size} unique value(s)")
    }

    @Test
    fun `delays should increase exponentially`() {
        // Take averages across multiple runs to smooth out jitter
        val avg1 = (1..100).map { retryPolicy.nextDelay(1).toMillis() }.average()
        val avg2 = (1..100).map { retryPolicy.nextDelay(2).toMillis() }.average()
        val avg3 = (1..100).map { retryPolicy.nextDelay(3).toMillis() }.average()

        assertTrue(avg2 > avg1, "Attempt 2 avg ($avg2) should be greater than attempt 1 avg ($avg1)")
        assertTrue(avg3 > avg2, "Attempt 3 avg ($avg3) should be greater than attempt 2 avg ($avg2)")
    }
}
