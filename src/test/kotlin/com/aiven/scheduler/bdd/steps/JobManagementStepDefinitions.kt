package com.aiven.scheduler.bdd.steps

import com.aiven.scheduler.bdd.ScenarioContext
import com.aiven.scheduler.dto.CreateJobRequest
import com.aiven.scheduler.dto.JobDetail
import com.aiven.scheduler.model.Job
import io.cucumber.datatable.DataTable
import io.cucumber.java.Before
import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.*
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.r2dbc.core.awaitRowsUpdated
import org.springframework.test.web.reactive.server.WebTestClient
import org.springframework.test.web.reactive.server.expectBody
import java.time.Instant

class JobManagementStepDefinitions(
    @Autowired private val ctx: ScenarioContext,
    @Autowired private val webTestClient: WebTestClient,
    @Autowired private val db: DatabaseClient,
) {

    @Before
    fun cleanDatabase() {
        runBlocking {
            db.sql("DELETE FROM job_attempts").fetch().awaitRowsUpdated()
            db.sql("DELETE FROM jobs").fetch().awaitRowsUpdated()
        }
    }

    @Given("the caller has prepared a job request:")
    fun `the caller has prepared a job request`(data: DataTable) {
        val row = data.asMaps().first()
        val request = CreateJobRequest(
            type = row["type"]!!,
            priority = row["priority"]?.toInt() ?: 0,
            maxAttempts = row["maxAttempts"]?.toInt() ?: 5,
            cronExpr = row["cronExpr"],
        )
        ctx.objects["jobRequest"] = request
    }

    @Given("the payload contains:")
    fun `the payload contains`(data: DataTable) {
        val payload = mutableMapOf<String, Any>()
        data.asMaps().forEach { row ->
            val value = row["value"]!!
            payload[row["key"]!!] = when {
                value == "true" -> true
                value == "false" -> false
                value.toLongOrNull() != null -> value.toLong()
                else -> value
            }
        }

        val existingRequest = ctx.objects["jobRequest"] as? CreateJobRequest
        if (existingRequest != null) {
            ctx.objects["jobRequest"] = existingRequest.copy(payload = payload)
        } else {
            ctx.objects["payload"] = payload
        }
    }

    @Given("a job exists in the system with type {string}")
    fun `a job exists in the system with type`(type: String) {
        @Suppress("UNCHECKED_CAST")
        val payload = ctx.objects["payload"] as? Map<String, Any?> ?: mapOf("message" to "test")
        val request = CreateJobRequest(
            type = type,
            payload = payload,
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

    @When("the GET job detail endpoint is called")
    fun `the GET job detail endpoint is called`() {
        val jobId = ctx.objects["jobId"] as String
        ctx.responseSpec = webTestClient
            .get()
            .uri("/api/jobs/$jobId")
            .exchange()
    }

    @When("the DELETE job endpoint is called")
    fun `the DELETE job endpoint is called`() {
        val jobId = ctx.objects["jobId"] as String
        ctx.responseSpec = webTestClient
            .delete()
            .uri("/api/jobs/$jobId")
            .exchange()
    }

    @Then("the response contains a job with type {string}")
    fun `the response contains a job with type`(type: String) {
        val job = ctx.responseSpec!!
            .expectBody<Job>()
            .returnResult()
            .responseBody!!

        assertEquals(type, job.type)
        ctx.objects["jobId"] = job.id.toString()
        ctx.objects["lastCreatedJob"] = job
    }

    @Then("the response contains a job with status {string}")
    fun `the response contains a job with status`(status: String) {
        val job = ctx.objects["lastCreatedJob"] as Job
        assertEquals(status, job.status.name)
    }

    @Then("the response contains a list of jobs")
    fun `the response contains a list of jobs`() {
        val jobs = ctx.responseSpec!!
            .expectBody<List<Map<String, Any?>>>()
            .returnResult()
            .responseBody!!

        assertFalse(jobs.isEmpty(), "Job list should not be empty")
    }

    @Then("all returned jobs have status {string}")
    fun `all returned jobs have status`(status: String) {
        val jobs = ctx.responseSpec!!
            .expectBody<List<Map<String, Any?>>>()
            .returnResult()
            .responseBody!!

        jobs.forEach { job ->
            assertEquals(status, job["status"], "Job ${job["id"]} should have status $status")
        }
    }

    @Then("all returned jobs have type {string}")
    fun `all returned jobs have type`(type: String) {
        val jobs = ctx.responseSpec!!
            .expectBody<List<Map<String, Any?>>>()
            .returnResult()
            .responseBody!!

        jobs.forEach { job ->
            assertEquals(type, job["type"], "Job ${job["id"]} should have type $type")
        }
    }

    @Then("the response contains the job detail")
    fun `the response contains the job detail`() {
        val detail = ctx.responseSpec!!
            .expectBody<JobDetail>()
            .returnResult()
            .responseBody!!

        assertNotNull(detail.job, "Job detail should contain job")
        assertNotNull(detail.attempts, "Job detail should contain attempts")
    }

    @Then("the response message is {string}")
    fun `the response message is`(message: String) {
        val body = ctx.responseSpec!!
            .expectBody<Map<String, String>>()
            .returnResult()
            .responseBody!!

        assertEquals(message, body["message"])
    }

    @Given("a job that has failed exists in the system")
    fun `a job that has failed exists in the system`() {
        val request = CreateJobRequest(
            type = "simulated_work",
            payload = mapOf("durationMs" to 10, "shouldFail" to true),
            maxAttempts = 1,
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

        Thread.sleep(3000)

        val detail = webTestClient
            .get()
            .uri("/api/jobs/${response.id}")
            .exchange()
            .expectStatus().isOk
            .expectBody<JobDetail>()
            .returnResult()
            .responseBody!!

        assertEquals("FAILED", detail.job.status.name, "Job should be in FAILED state for this test")
    }

    @When("the retry endpoint is called for that job")
    fun `the retry endpoint is called for that job`() {
        val jobId = ctx.objects["jobId"] as String
        ctx.responseSpec = webTestClient
            .post()
            .uri("/api/jobs/$jobId/retry")
            .exchange()
    }

    @Given("the caller has prepared a minimal job request with type {string}")
    fun `the caller has prepared a minimal job request with type`(type: String) {
        ctx.objects["jobRequest"] = CreateJobRequest(type = type)
    }

    @Given("the job is scheduled to run in the future")
    fun `the job is scheduled to run in the future`() {
        val existingRequest = ctx.objects["jobRequest"] as CreateJobRequest
        val futureTime = Instant.now().plusSeconds(3600)
        ctx.objects["jobRequest"] = existingRequest.copy(runAt = futureTime)
        ctx.objects["scheduledRunAt"] = futureTime.toString()
    }

    @Then("the job should not be picked up immediately")
    fun `the job should not be picked up immediately`() {
        Thread.sleep(1000)

        val jobId = ctx.objects["jobId"] as? String ?: (ctx.objects["lastCreatedJob"] as Job).id.toString()
        val detail = webTestClient
            .get()
            .uri("/api/jobs/$jobId")
            .exchange()
            .expectStatus().isOk
            .expectBody<JobDetail>()
            .returnResult()
            .responseBody!!

        assertEquals("PENDING", detail.job.status.name, "Future scheduled job should still be PENDING")
    }
}
