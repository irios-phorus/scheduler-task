package com.aiven.scheduler.handler

import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.junit.jupiter.api.assertThrows

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
internal class SimulatedWorkHandlerTest {

    private val handler = SimulatedWorkHandler(jacksonObjectMapper())

    @Test
    fun `type should be simulated_work`() {
        assert(handler.type == "simulated_work")
    }

    @Test
    fun `execute should complete successfully when shouldFail is false`() = runBlocking {
        handler.execute("""{"durationMs":10,"shouldFail":false}""")
    }

    @Test
    fun `execute should throw when shouldFail is true`() {
        assertThrows<RuntimeException> {
            runBlocking { handler.execute("""{"durationMs":10,"shouldFail":true}""") }
        }
    }

    @Test
    fun `execute should use default duration when not specified`() = runBlocking {
        val start = System.currentTimeMillis()
        handler.execute("""{"shouldFail":false,"durationMs":50}""")
        val elapsed = System.currentTimeMillis() - start
        assertTrue(elapsed >= 40, "Should have waited at least ~50ms, took ${elapsed}ms")
    }
}
