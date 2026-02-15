package com.aiven.scheduler.dto

data class QueueMetrics(
    val queue: Map<String, Long>,
    val lastHour: LastHourMetrics,
    val executionTime: ExecutionTimeMetrics,
)

data class LastHourMetrics(
    val completed: Long,
    val failed: Long,
)

data class ExecutionTimeMetrics(
    val avgMs: Long,
    val p50Ms: Long,
    val p95Ms: Long,
    val totalProcessed: Long,
)
