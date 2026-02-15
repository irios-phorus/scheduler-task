package com.aiven.scheduler.service

import com.aiven.scheduler.dto.QueueMetrics
import com.aiven.scheduler.repositories.MetricsRepository
import org.springframework.stereotype.Service

@Service
class MetricsService(
    private val repository: MetricsRepository,
) {

    suspend fun getQueueMetrics(): QueueMetrics =
        repository.getMetrics()
}
