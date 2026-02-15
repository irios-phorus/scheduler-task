package com.aiven.scheduler.bdd

import io.cucumber.spring.ScenarioScope
import org.springframework.stereotype.Component
import org.springframework.test.web.reactive.server.WebTestClient

@Component
@ScenarioScope
class ScenarioContext {
    val objects = mutableMapOf<String, Any>()
    var responseSpec: WebTestClient.ResponseSpec? = null
}
