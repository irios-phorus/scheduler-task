package com.aiven.scheduler.dto

import com.aiven.scheduler.model.Job
import com.aiven.scheduler.model.JobStatus
import java.time.Instant
import java.util.UUID

data class JobResponse(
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
) {
    companion object {
        fun from(job: Job) = JobResponse(
            id = job.id,
            type = job.type,
            payload = job.payload,
            priority = job.priority,
            status = job.status,
            runAt = job.runAt,
            cronExpr = job.cronExpr,
            claimedBy = job.claimedBy,
            claimedAt = job.claimedAt,
            startedAt = job.startedAt,
            completedAt = job.completedAt,
            attempt = job.attempt,
            maxAttempts = job.maxAttempts,
            lastError = job.lastError,
            createdAt = job.createdAt,
            updatedAt = job.updatedAt,
        )
    }
}
