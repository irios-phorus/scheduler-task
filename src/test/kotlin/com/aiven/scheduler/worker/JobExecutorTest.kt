package com.aiven.scheduler.worker

import com.aiven.scheduler.config.InstanceId
import com.aiven.scheduler.config.PollerConfig
import com.aiven.scheduler.handler.JobHandler
import com.aiven.scheduler.model.AttemptStatus
import com.aiven.scheduler.model.Job
import com.aiven.scheduler.model.JobStatus
import com.aiven.scheduler.repositories.JobRepository
import io.mockk.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import java.time.Duration
import java.time.Instant
import java.util.*

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
internal class JobExecutorTest {

    private val repository = mockk<JobRepository>(relaxed = true)
    private val instanceId = mockk<InstanceId>()
    private val config = PollerConfig(jobExecutionTimeout = Duration.ofMillis(500))
    private val retryPolicy = RetryPolicy(config)

    private lateinit var executor: JobExecutor

    private val testHandler = object : JobHandler {
        override val type = "test"
        var executed = false
        override suspend fun execute(payload: String) {
            executed = true
        }
    }

    private val failingHandler = object : JobHandler {
        override val type = "failing"
        override suspend fun execute(payload: String) {
            throw RuntimeException("Handler failed")
        }
    }

    private val slowHandler = object : JobHandler {
        override val type = "slow"
        override suspend fun execute(payload: String) {
            delay(2000)
        }
    }

    @BeforeEach
    fun setUp() {
        clearMocks(repository)
        testHandler.executed = false
        every { instanceId.value } returns "test_instance_1"
        coEvery { repository.markRunning(any()) } just Runs
        coEvery { repository.markCompleted(any()) } just Runs
        coEvery { repository.markFailed(any(), any(), any()) } just Runs
        coEvery { repository.recordAttempt(any(), any(), any(), any(), any(), any(), any()) } just Runs

        executor = JobExecutor(repository, listOf(testHandler, failingHandler, slowHandler), instanceId, config, retryPolicy)
    }

    @Test
    fun `execute should mark job as running then completed on success`() = runBlocking {
        val job = createJob(type = "test")

        executor.execute(job)

        coVerify(ordering = Ordering.ORDERED) {
            repository.markRunning(job.id)
            repository.markCompleted(job.id)
            repository.recordAttempt(
                jobId = job.id,
                attempt = 1,
                instanceId = "test_instance_1",
                startedAt = any(),
                finishedAt = any(),
                status = AttemptStatus.COMPLETED,
                errorMessage = null,
            )
        }
    }

    @Test
    fun `execute should call the correct handler`() = runBlocking {
        val job = createJob(type = "test")
        executor.execute(job)
        assert(testHandler.executed) { "Handler should have been executed" }
    }

    @Test
    fun `execute should mark job as failed when handler throws and retries available`() = runBlocking {
        val job = createJob(type = "failing", attempt = 0, maxAttempts = 3)

        executor.execute(job)

        coVerify {
            repository.markRunning(job.id)
            repository.markFailed(job.id, match { it.contains("Handler failed") }, any())
            repository.recordAttempt(
                jobId = job.id,
                attempt = 1,
                instanceId = "test_instance_1",
                startedAt = any(),
                finishedAt = any(),
                status = AttemptStatus.FAILED,
                errorMessage = match { it.contains("Handler failed") },
            )
        }
    }

    @Test
    fun `execute should mark job as terminal failure when max attempts reached`() = runBlocking {
        val job = createJob(type = "failing", attempt = 4, maxAttempts = 5)

        executor.execute(job)

        coVerify {
            repository.markFailed(job.id, match { it.contains("Handler failed") }, isNull())
        }
    }

    @Test
    fun `execute should mark failed with no handler registered`() = runBlocking {
        val job = createJob(type = "unknown_type")

        executor.execute(job)

        coVerify {
            repository.markFailed(job.id, match { it.contains("No handler registered") }, isNull())
        }
        coVerify(exactly = 0) { repository.markRunning(any()) }
    }

    @Test
    fun `execute should schedule next cron run on success for recurring job`() = runBlocking {
        val job = createJob(type = "test", cronExpr = "0 * * * * *")
        coEvery { repository.scheduleNextCronRun(any(), any()) } returns job

        executor.execute(job)

        coVerify { repository.scheduleNextCronRun(job, any()) }
    }

    @Test
    fun `execute should not schedule cron for one time job`() = runBlocking {
        val job = createJob(type = "test", cronExpr = null)

        executor.execute(job)

        coVerify(exactly = 0) { repository.scheduleNextCronRun(any(), any()) }
    }

    @Test
    fun `execute should fail job when handler times out`() = runBlocking {
        val job = createJob(type = "slow", attempt = 0, maxAttempts = 3)

        executor.execute(job)

        coVerify {
            repository.markRunning(job.id)
            repository.markFailed(job.id, match { it.contains("timed out") }, any())
            repository.recordAttempt(
                jobId = job.id,
                attempt = 1,
                instanceId = "test_instance_1",
                startedAt = any(),
                finishedAt = any(),
                status = AttemptStatus.FAILED,
                errorMessage = match { it.contains("timed out") },
            )
        }
    }

    private fun createJob(
        type: String,
        attempt: Int = 0,
        maxAttempts: Int = 5,
        cronExpr: String? = null,
    ) = Job(
        id = UUID.randomUUID(),
        type = type,
        payload = """{"message":"test"}""",
        priority = 0,
        status = JobStatus.CLAIMED,
        runAt = Instant.now(),
        cronExpr = cronExpr,
        claimedBy = "test-instance-1",
        claimedAt = Instant.now(),
        startedAt = null,
        completedAt = null,
        attempt = attempt,
        maxAttempts = maxAttempts,
        lastError = null,
        createdAt = Instant.now(),
        updatedAt = Instant.now(),
    )
}
