package com.aiven.scheduler.handler

import com.fasterxml.jackson.databind.ObjectMapper
import kotlinx.coroutines.delay
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

@Component
class SimulatedWorkHandler(private val objectMapper: ObjectMapper) : JobHandler {
    override val type = "simulated_work"
    private val logger = LoggerFactory.getLogger(javaClass)

    override suspend fun execute(payload: String) {
        val node = objectMapper.readTree(payload)
        val durationMs = node.get("durationMs")?.asLong() ?: 1000L
        val shouldFail = node.get("shouldFail")?.asBoolean() ?: false

        logger.info("Simulating work for ${durationMs}ms [shouldFail=$shouldFail]")
        delay(durationMs)

        if (shouldFail) {
            throw RuntimeException("Simulated failure as requested")
        }
        logger.info("Simulated work completed successfully")
    }
}
