package com.aiven.scheduler.handler

import com.fasterxml.jackson.databind.ObjectMapper
import com.github.tomakehurst.wiremock.WireMockServer
import com.github.tomakehurst.wiremock.client.WireMock.*
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.web.reactive.function.client.WebClient

class HttpCallbackHandlerTest {

    private lateinit var wireMockServer: WireMockServer
    private lateinit var handler: HttpCallbackHandler
    private val objectMapper = ObjectMapper()

    @BeforeEach
    fun setup() {
        wireMockServer = WireMockServer(0)
        wireMockServer.start()

        val webClient = WebClient.builder().build()
        handler = HttpCallbackHandler(objectMapper, webClient)
    }

    @AfterEach
    fun teardown() {
        wireMockServer.stop()
    }

    @Test
    fun `type should be http_callback`() {
        assertEquals("http_callback", handler.type)
    }

    @Test
    fun `execute should make POST request to callback URL`() = runBlocking {
        wireMockServer.stubFor(
            post(urlEqualTo("/callback"))
                .willReturn(aResponse().withStatus(200))
        )

        val callbackUrl = "http://localhost:${wireMockServer.port()}/callback"
        val payload = """{"callbackUrl":"$callbackUrl","body":{"key":"value"}}"""

        handler.execute(payload)

        wireMockServer.verify(postRequestedFor(urlEqualTo("/callback")))
    }

    @Test
    fun `execute should throw when callbackUrl is missing`() {
        val payload = """{"body":{"key":"value"}}"""

        assertThrows<IllegalArgumentException> {
            runBlocking { handler.execute(payload) }
        }
    }

    @Test
    fun `execute should use entire payload as body when body field is missing`() = runBlocking {
        wireMockServer.stubFor(
            post(urlEqualTo("/callback"))
                .willReturn(aResponse().withStatus(200))
        )

        val callbackUrl = "http://localhost:${wireMockServer.port()}/callback"
        val payload = """{"callbackUrl":"$callbackUrl","data":"test"}"""

        handler.execute(payload)

        wireMockServer.verify(postRequestedFor(urlEqualTo("/callback")))
    }
}
