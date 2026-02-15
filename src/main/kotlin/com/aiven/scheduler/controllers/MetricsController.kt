package com.aiven.scheduler.controllers

import com.aiven.scheduler.dto.QueueMetrics
import com.aiven.scheduler.service.MetricsService
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api")
class MetricsController(private val metricsService: MetricsService) {

    @GetMapping("/metrics")
    @ResponseStatus(HttpStatus.OK)
    suspend fun getMetrics(): QueueMetrics =
        metricsService.getQueueMetrics()
}
