package com.aiven.scheduler.handler

import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.junit.jupiter.api.assertDoesNotThrow

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
internal class LogHandlerTest {

    private val handler = LogHandler(jacksonObjectMapper())

    @Test
    fun `type should be log`() {
        assert(handler.type == "log")
    }

    @Test
    fun `execute should handle payload with message field`() = runBlocking {
        assertDoesNotThrow {
            runBlocking { handler.execute("""{"message":"Test log message"}""") }
        }
    }

    @Test
    fun `execute should handle payload without message field`() = runBlocking {
        assertDoesNotThrow {
            runBlocking { handler.execute("""{"data":"some data"}""") }
        }
    }
}
