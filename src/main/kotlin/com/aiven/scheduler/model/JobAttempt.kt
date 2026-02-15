package com.aiven.scheduler.model

import java.time.Instant
import java.util.UUID

data class JobAttempt(
    val id: UUID,
    val jobId: UUID,
    val attempt: Int,
    val instanceId: String,
    val startedAt: Instant,
    val finishedAt: Instant?,
    val status: AttemptStatus,
    val errorMessage: String?,
    val durationMs: Long?,
)

enum class AttemptStatus {
    COMPLETED,
    FAILED,
}
