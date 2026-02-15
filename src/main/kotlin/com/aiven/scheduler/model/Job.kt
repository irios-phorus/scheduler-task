package com.aiven.scheduler.model

import java.time.Instant
import java.util.UUID

data class Job(
    val id: UUID,
    val type: String,
    val payload: String,
    val priority: Int,
    val status: JobStatus,
    val runAt: Instant,
    val cronExpr: String?,
    val claimedBy: String?,
    val claimedAt: Instant?,
    val startedAt: Instant?,
    val completedAt: Instant?,
    val attempt: Int,
    val maxAttempts: Int,
    val lastError: String?,
    val createdAt: Instant,
    val updatedAt: Instant,
)

enum class JobStatus {
    PENDING,
    CLAIMED,
    RUNNING,
    COMPLETED,
    FAILED,
}

