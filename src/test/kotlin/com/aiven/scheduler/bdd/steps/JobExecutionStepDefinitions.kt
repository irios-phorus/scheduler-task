package com.aiven.scheduler.bdd.steps

import com.aiven.scheduler.bdd.ScenarioContext
import com.aiven.scheduler.dto.CreateJobRequest
import com.aiven.scheduler.dto.JobDetail
import com.aiven.scheduler.dto.QueueMetrics
import com.aiven.scheduler.model.Job
import com.github.tomakehurst.wiremock.WireMockServer
import com.github.tomakehurst.wiremock.client.WireMock.*
import io.cucumber.java.AfterAll
import io.cucumber.java.BeforeAll
import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import org.junit.jupiter.api.Assertions.*
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.test.web.reactive.server.WebTestClient
import org.springframework.test.web.reactive.server.expectBody
import java.time.Instant
import java.time.OffsetDateTime

class JobExecutionStepDefinitions(
    @Autowired private val ctx: ScenarioContext,
    @Autowired private val webTestClient: WebTestClient,
    @Autowired private val db: DatabaseClient,
) {

    companion object {
        val wireMockServer = WireMockServer(9090)
    }

    @When("the job is created via API")
    fun `the job is created via API`() {
        val request = ctx.objects["jobRequest"] as? CreateJobRequest ?: CreateJobRequest(
            type = "log",
            payload = mapOf("message" to "test"),
        )

        val response = webTestClient
            .post()
            .uri("/api/jobs")
            .bodyValue(request)
            .exchange()
            .expectStatus().isCreated
            .expectBody<Job>()
            .returnResult()
            .responseBody!!

        ctx.objects["jobId"] = response.id.toString()
        ctx.objects["lastCreatedJob"] = response
    }

    @When("the system processes jobs for {int} seconds")
    fun `the system processes jobs for seconds`(seconds: Int) {
        Thread.sleep(seconds * 1000L)
    }

    @Then("the job status should be {string}")
    fun `the job status should be`(expectedStatus: String) {
        val jobId = ctx.objects["jobId"] as String

        val detail = webTestClient
            .get()
            .uri("/api/jobs/$jobId")
            .exchange()
            .expectStatus().isOk
            .expectBody<JobDetail>()
            .returnResult()
            .responseBody!!

        assertEquals(expectedStatus, detail.job.status.name,
            "Expected job status $expectedStatus but got ${detail.job.status}")
    }

    @Then("the job should have {int} attempt recorded")
    fun `the job should have N attempt recorded`(expectedAttempts: Int) {
        val jobId = ctx.objects["jobId"] as String

        val detail = webTestClient
            .get()
            .uri("/api/jobs/$jobId")
            .exchange()
            .expectStatus().isOk
            .expectBody<JobDetail>()
            .returnResult()
            .responseBody!!

        assertTrue(detail.attempts.size >= expectedAttempts,
            "Expected at least $expectedAttempts attempt(s), got ${detail.attempts.size}")
    }

    @Then("the job should have multiple attempts recorded")
    fun `the job should have multiple attempts recorded`() {
        val jobId = ctx.objects["jobId"] as String

        val detail = webTestClient
            .get()
            .uri("/api/jobs/$jobId")
            .exchange()
            .expectStatus().isOk
            .expectBody<JobDetail>()
            .returnResult()
            .responseBody!!

        assertTrue(detail.attempts.size >= 2,
            "Expected multiple attempts, got ${detail.attempts.size}")
    }

    @Given("a low priority job is created with priority {int}")
    fun `a low priority job is created with priority`(priority: Int) {
        val sharedRunAt = Instant.now().plusSeconds(2)
        ctx.objects["priorityTestRunAt"] = sharedRunAt

        val request = CreateJobRequest(
            type = "simulated_work",
            payload = mapOf("durationMs" to 100, "shouldFail" to false),
            priority = priority,
            runAt = sharedRunAt,
        )

        val response = webTestClient
            .post()
            .uri("/api/jobs")
            .bodyValue(request)
            .exchange()
            .expectStatus().isCreated
            .expectBody<Job>()
            .returnResult()
            .responseBody!!

        ctx.objects["lowPriorityJobId"] = response.id.toString()
    }

    @Given("a high priority job is created with priority {int}")
    fun `a high priority job is created with priority`(priority: Int) {
        val sharedRunAt = ctx.objects["priorityTestRunAt"] as Instant

        val request = CreateJobRequest(
            type = "simulated_work",
            payload = mapOf("durationMs" to 100, "shouldFail" to false),
            priority = priority,
            runAt = sharedRunAt,
        )

        val response = webTestClient
            .post()
            .uri("/api/jobs")
            .bodyValue(request)
            .exchange()
            .expectStatus().isCreated
            .expectBody<Job>()
            .returnResult()
            .responseBody!!

        ctx.objects["highPriorityJobId"] = response.id.toString()
    }

    @Then("the high priority job should be completed first")
    fun `the high priority job should be completed first`() {
        val highPriorityJobId = ctx.objects["highPriorityJobId"] as String
        val lowPriorityJobId = ctx.objects["lowPriorityJobId"] as String

        val highPriorityDetail = webTestClient
            .get()
            .uri("/api/jobs/$highPriorityJobId")
            .exchange()
            .expectStatus().isOk
            .expectBody<JobDetail>()
            .returnResult()
            .responseBody!!

        val lowPriorityDetail = webTestClient
            .get()
            .uri("/api/jobs/$lowPriorityJobId")
            .exchange()
            .expectStatus().isOk
            .expectBody<JobDetail>()
            .returnResult()
            .responseBody!!

        assertEquals("COMPLETED", highPriorityDetail.job.status.name,
            "High priority job should be completed, but was ${highPriorityDetail.job.status}")
        assertEquals("COMPLETED", lowPriorityDetail.job.status.name,
            "Low priority job should be completed, but was ${lowPriorityDetail.job.status}")

        val highStarted = highPriorityDetail.attempts.minOfOrNull { it.startedAt }
        val lowStarted = lowPriorityDetail.attempts.minOfOrNull { it.startedAt }

        assertNotNull(highStarted, "High priority job should have attempts")
        assertNotNull(lowStarted, "Low priority job should have attempts")
        assertTrue(highStarted!! <= lowStarted!!,
            "High priority job should start before or at same time as low priority job. " +
            "High started: $highStarted, Low started: $lowStarted")
    }

    @Then("the response contains queue metrics")
    fun `the response contains queue metrics`() {
        val metrics = ctx.responseSpec!!
            .expectBody<QueueMetrics>()
            .returnResult()
            .responseBody!!

        assertNotNull(metrics.queue, "Metrics should contain queue data")
        assertNotNull(metrics.lastHour, "Metrics should contain lastHour data")
        assertNotNull(metrics.executionTime, "Metrics should contain executionTime data")
    }

    @Given("a cron job is created with expression {string}")
    fun `a cron job is created with expression`(cronExpr: String) {
        val request = CreateJobRequest(
            type = "log",
            payload = mapOf("message" to "Cron job test"),
            cronExpr = cronExpr,
        )

        val response = webTestClient
            .post()
            .uri("/api/jobs")
            .bodyValue(request)
            .exchange()
            .expectStatus().isCreated
            .expectBody<Job>()
            .returnResult()
            .responseBody!!

        ctx.objects["cronJobId"] = response.id.toString()
        ctx.objects["originalRunAt"] = response.runAt.toString()
    }

    @Then("the cron job should be rescheduled with a new run time")
    fun `the cron job should be rescheduled with a new run time`() {
        val originalJobId = ctx.objects["cronJobId"] as String
        val originalRunAt = Instant.parse(ctx.objects["originalRunAt"] as String)

        val originalDetail = webTestClient
            .get()
            .uri("/api/jobs/$originalJobId")
            .exchange()
            .expectStatus().isOk
            .expectBody<JobDetail>()
            .returnResult()
            .responseBody!!

        assertEquals("COMPLETED", originalDetail.job.status.name,
            "Original cron job should be COMPLETED after execution")
        assertTrue(originalDetail.attempts.isNotEmpty(),
            "Original cron job should have at least one attempt recorded")

        val jobs = webTestClient
            .get()
            .uri("/api/jobs?status=PENDING&type=log")
            .exchange()
            .expectStatus().isOk
            .expectBody<List<Job>>()
            .returnResult()
            .responseBody!!

        val rescheduledJob = jobs.find { it.cronExpr != null && it.runAt.isAfter(originalRunAt) }
        assertNotNull(rescheduledJob,
            "A new PENDING cron job should exist with runAt after $originalRunAt. Found jobs: ${jobs.map { "${it.id}: runAt=${it.runAt}" }}")
        assertTrue(rescheduledJob!!.runAt.isAfter(originalRunAt),
            "Rescheduled cron job runAt should be after original. Original: $originalRunAt, New: ${rescheduledJob.runAt}")
    }

    @Given("{int} jobs are created with type {string} and duration {int}ms")
    fun `N jobs are created with type and duration`(count: Int, type: String, durationMs: Int) {
        val jobIds = mutableListOf<String>()

        repeat(count) {
            val request = CreateJobRequest(
                type = type,
                payload = mapOf("durationMs" to durationMs, "shouldFail" to false),
                maxAttempts = 3,
            )

            val response = webTestClient
                .post()
                .uri("/api/jobs")
                .bodyValue(request)
                .exchange()
                .expectStatus().isCreated
                .expectBody<Job>()
                .returnResult()
                .responseBody!!

            jobIds.add(response.id.toString())
        }

        ctx.objects["batchJobIds"] = jobIds
    }

    @Then("all jobs should be completed")
    fun `all jobs should be completed`() {
        @Suppress("UNCHECKED_CAST")
        val jobIds = ctx.objects["batchJobIds"] as List<String>

        jobIds.forEach { jobId ->
            val detail = webTestClient
                .get()
                .uri("/api/jobs/$jobId")
                .exchange()
                .expectStatus().isOk
                .expectBody<JobDetail>()
                .returnResult()
                .responseBody!!

            assertEquals("COMPLETED", detail.job.status.name,
                "Job $jobId should be completed but was ${detail.job.status}")
        }
    }

    @Then("the metrics should contain execution time statistics")
    fun `the metrics should contain execution time statistics`() {
        val metrics = ctx.responseSpec!!
            .expectBody<QueueMetrics>()
            .returnResult()
            .responseBody!!

        assertNotNull(metrics.executionTime, "Metrics should contain executionTime")
        assertNotNull(metrics.executionTime.avgMs, "Execution time should have avgMs")
        assertNotNull(metrics.executionTime.p50Ms, "Execution time should have p50Ms")
        assertNotNull(metrics.executionTime.p95Ms, "Execution time should have p95Ms")
    }

    @Given("a job is created and manually marked as stale claimed")
    fun `a job is created and manually marked as stale claimed`() {
        // Create job with run_at in far future so poller ignores it
        val futureRunAt = Instant.now().plusSeconds(3600)
        val request = CreateJobRequest(
            type = "log",
            payload = mapOf("message" to "Stale recovery test"),
            runAt = futureRunAt,
        )

        val response = webTestClient
            .post()
            .uri("/api/jobs")
            .bodyValue(request)
            .exchange()
            .expectStatus().isCreated
            .expectBody<Job>()
            .returnResult()
            .responseBody!!

        ctx.objects["staleJobId"] = response.id.toString()

        // Manually mark as CLAIMED with an old timestamp to simulate a crashed instance
        // The stale timeout in test config is 10s, so 60s ago is definitely stale
        val staleTime = OffsetDateTime.now().minusSeconds(60)
        db.sql("""
            UPDATE jobs 
            SET status = 'CLAIMED', 
                claimed_by = 'crashed_instance', 
                claimed_at = :claimedAt
            WHERE id = :id::uuid
        """)
            .bind("claimedAt", staleTime)
            .bind("id", response.id.toString())
            .fetch()
            .rowsUpdated()
            .block()
    }

    @When("the system waits for stale recovery to run")
    fun `the system waits for stale recovery to run`() {
        // Stale check interval is 5s in test config, wait for it to run
        Thread.sleep(8000)
    }

    @Then("the stale job should be returned to pending status")
    fun `the stale job should be returned to pending status`() {
        val jobId = ctx.objects["staleJobId"] as String

        val detail = webTestClient
            .get()
            .uri("/api/jobs/$jobId")
            .exchange()
            .expectStatus().isOk
            .expectBody<JobDetail>()
            .returnResult()
            .responseBody!!

        assertEquals("PENDING", detail.job.status.name,
            "Stale job should be recovered to PENDING, but was ${detail.job.status}")
        assertNull(detail.job.claimedBy,
            "Recovered job should have null claimedBy")
    }

    @Given("the payload contains an HTTP callback configuration")
    fun `the payload contains an HTTP callback configuration`() {
        wireMockServer.stubFor(
            post(urlEqualTo("/callback"))
                .willReturn(
                    aResponse()
                        .withStatus(200)
                        .withBody("""{"status":"ok"}""")
                )
        )

        val callbackUrl = "http://localhost:${wireMockServer.port()}/callback"

        val existingRequest = ctx.objects["jobRequest"] as? CreateJobRequest
            ?: CreateJobRequest(type = "http_callback")

        ctx.objects["jobRequest"] = existingRequest.copy(
            payload = mapOf(
                "callbackUrl" to callbackUrl,
                "body" to mapOf("test" to "data")
            )
        )
    }

    @Then("the callback endpoint should have been called with the correct body")
    fun `the callback endpoint should have been called with the correct body`() {
        wireMockServer.verify(
            postRequestedFor(urlEqualTo("/callback"))
                .withRequestBody(matchingJsonPath("$.test", equalTo("data")))
        )
    }
}

@BeforeAll
fun setup() {
    JobExecutionStepDefinitions.wireMockServer.start()
}

@AfterAll
fun teardown() {
    JobExecutionStepDefinitions.wireMockServer.stop()
}
