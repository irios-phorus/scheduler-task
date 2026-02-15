package com.aiven.scheduler.handler

import com.fasterxml.jackson.databind.ObjectMapper
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

@Component
class LogHandler(private val objectMapper: ObjectMapper) : JobHandler {
    override val type = "log"
    private val logger = LoggerFactory.getLogger(javaClass)

    override suspend fun execute(payload: String) {
        val node = objectMapper.readTree(payload)
        val message = node.get("message")?.asText() ?: payload
        logger.info("LOG JOB executed: $message")
    }
}
