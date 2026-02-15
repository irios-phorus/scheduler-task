package com.aiven.scheduler.bdd.steps

import com.aiven.scheduler.bdd.ScenarioContext
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.test.web.reactive.server.WebTestClient

class BaseStepDefinitions(
    @Autowired private val ctx: ScenarioContext,
    @Autowired private val webTestClient: WebTestClient,
) {

    @When("the GET {string} endpoint is called")
    fun `the GET endpoint is called`(path: String) {
        ctx.responseSpec = webTestClient
            .get()
            .uri(path)
            .exchange()
    }

    @When("the POST {string} endpoint is called")
    fun `the POST endpoint is called`(path: String) {
        val body = ctx.objects["jobRequest"] ?: error("No jobRequest in context")

        ctx.responseSpec = webTestClient
            .post()
            .uri(path)
            .bodyValue(body)
            .exchange()
    }

    @When("the DELETE {string} endpoint is called")
    fun `the DELETE endpoint is called`(path: String) {
        ctx.responseSpec = webTestClient
            .delete()
            .uri(path)
            .exchange()
    }

    @Then("the service returns HTTP {int}")
    fun `the service returns HTTP`(statusCode: Int) {
        ctx.responseSpec!!.expectStatus().isEqualTo(statusCode)
    }
}
