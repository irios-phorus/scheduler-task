package com.aiven.scheduler.service

import com.aiven.scheduler.dto.CreateJobRequest
import com.aiven.scheduler.model.*
import com.aiven.scheduler.repositories.JobRepository
import io.mockk.*
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.assertDoesNotThrow
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import java.time.Instant
import java.util.UUID

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
internal class JobServiceTest {

    private val repository = mockk<JobRepository>()
    private lateinit var service: JobService

    @BeforeEach
    fun setUp() {
        clearMocks(repository)
        service = JobService(repository)
    }

    @Test
    fun `enqueue should create a job successfully`() = runBlocking {
        val request = CreateJobRequest(type = "log", payload = mapOf("message" to "test payload"))
        val expectedJob = createJob()

        coEvery { repository.create(request) } returns expectedJob

        val result = service.enqueue(request)

        assertEquals(expectedJob, result)
        coVerify { repository.create(request) }
    }

    @Test
    fun `enqueue should validate cron expression`(): Unit = runBlocking {
        val request = CreateJobRequest(type = "log", cronExpr = "not_a_valid_cron")

        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { service.enqueue(request) }
        }
    }

    @Test
    fun `enqueue should accept valid cron expression`() = runBlocking {
        val request = CreateJobRequest(type = "log", cronExpr = "0 * * * * *")
        val expectedJob = createJob(cronExpr = "0 * * * * *")

        coEvery { repository.create(request) } returns expectedJob

        val result = service.enqueue(request)
        assertEquals(expectedJob, result)
    }

    @Test
    fun `getById should return job detail when found`() = runBlocking {
        val jobId = UUID.randomUUID()
        val job = createJob(id = jobId)
        val attempts = listOf(
            JobAttempt(
                id = UUID.randomUUID(), jobId = jobId, attempt = 1,
                instanceId = "i1", startedAt = Instant.now(), finishedAt = Instant.now(),
                status = AttemptStatus.COMPLETED, errorMessage = null, durationMs = 100L,
            )
        )

        coEvery { repository.findById(jobId) } returns job
        coEvery { repository.findAttemptsByJobId(jobId) } returns attempts

        val result = service.getById(jobId)

        assertNotNull(result)
        assertEquals(job, result.job)
        assertEquals(1, result.attempts.size)
    }

    @Test
    fun `getById should throw when not found`(): Unit = runBlocking {
        val jobId = UUID.randomUUID()
        coEvery { repository.findById(jobId) } returns null

        assertThrows(NoSuchElementException::class.java) {
            runBlocking { service.getById(jobId) }
        }
    }

    @Test
    fun `listJobs should delegate to repository`() = runBlocking {
        val job = createJob()
        every { repository.findAll(JobStatus.PENDING, null) } returns flowOf(job)

        val result = service.listJobs(JobStatus.PENDING, null).toList()

        assertEquals(1, result.size)
        assertEquals(job, result[0])
    }

    @Test
    fun `retry should succeed when repository returns true`() = runBlocking {
        val jobId = UUID.randomUUID()
        coEvery { repository.retry(jobId) } returns true

        assertDoesNotThrow { runBlocking { service.retry(jobId) } }
    }

    @Test
    fun `retry should throw when repository returns false`(): Unit = runBlocking {
        val jobId = UUID.randomUUID()
        coEvery { repository.retry(jobId) } returns false

        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { service.retry(jobId) }
        }
    }

    @Test
    fun `cancel should succeed when repository returns true`() = runBlocking {
        val jobId = UUID.randomUUID()
        coEvery { repository.cancel(jobId) } returns true

        assertDoesNotThrow { runBlocking { service.cancel(jobId) } }
    }

    @Test
    fun `cancel should throw when repository returns false`(): Unit = runBlocking {
        val jobId = UUID.randomUUID()
        coEvery { repository.cancel(jobId) } returns false

        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { service.cancel(jobId) }
        }
    }

    private fun createJob(
        id: UUID = UUID.randomUUID(),
        cronExpr: String? = null,
    ) = Job(
        id = id,
        type = "log",
        payload = """{"message":"test payload"}""",
        priority = 0,
        status = JobStatus.PENDING,
        runAt = Instant.now(),
        cronExpr = cronExpr,
        claimedBy = null,
        claimedAt = null,
        startedAt = null,
        completedAt = null,
        attempt = 0,
        maxAttempts = 5,
        lastError = null,
        createdAt = Instant.now(),
        updatedAt = Instant.now(),
    )
}
