package com.aiven.scheduler.dto

import com.aiven.scheduler.model.AttemptStatus
import com.aiven.scheduler.model.JobAttempt
import java.time.Instant
import java.util.UUID

data class JobAttemptResponse(
    val id: UUID,
    val jobId: UUID,
    val attempt: Int,
    val instanceId: String,
    val startedAt: Instant,
    val finishedAt: Instant?,
    val status: AttemptStatus,
    val errorMessage: String?,
    val durationMs: Long?,
) {
    companion object {
        fun from(attempt: JobAttempt) = JobAttemptResponse(
            id = attempt.id,
            jobId = attempt.jobId,
            attempt = attempt.attempt,
            instanceId = attempt.instanceId,
            startedAt = attempt.startedAt,
            finishedAt = attempt.finishedAt,
            status = attempt.status,
            errorMessage = attempt.errorMessage,
            durationMs = attempt.durationMs,
        )
    }
}
