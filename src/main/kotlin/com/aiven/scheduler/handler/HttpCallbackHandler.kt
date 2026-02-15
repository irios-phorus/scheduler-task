package com.aiven.scheduler.handler

import com.fasterxml.jackson.databind.ObjectMapper
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import org.springframework.web.reactive.function.client.WebClient
import org.springframework.web.reactive.function.client.awaitBodilessEntity

@Component
class HttpCallbackHandler(
    private val objectMapper: ObjectMapper,
    private val webClient: WebClient,
) : JobHandler {
    override val type = "http_callback"
    private val logger = LoggerFactory.getLogger(javaClass)

    override suspend fun execute(payload: String) {
        val node = objectMapper.readTree(payload)
        val callbackUrl = node.get("callbackUrl")?.asText()
            ?: throw IllegalArgumentException("Missing 'callbackUrl' in payload")
        val body = node.get("body") ?: node

        logger.info("Calling back to $callbackUrl")
        webClient.post()
            .uri(callbackUrl)
            .bodyValue(body)
            .retrieve()
            .awaitBodilessEntity()
    }
}
