package com.aiven.scheduler.repositories

import com.aiven.scheduler.model.AttemptStatus
import com.aiven.scheduler.model.Job
import com.aiven.scheduler.model.JobAttempt
import com.aiven.scheduler.model.JobStatus
import io.r2dbc.spi.Row
import java.time.Instant
import java.util.UUID

fun Row.toJob(): Job = Job(
    id = get("id", UUID::class.java)!!,
    type = get("type", String::class.java)!!,
    payload = get("payload", String::class.java)!!,
    priority = get("priority", Integer::class.java)!!.toInt(),
    status = JobStatus.valueOf(get("status", String::class.java)!!),
    runAt = get("run_at", Instant::class.java)!!,
    cronExpr = get("cron_expr", String::class.java),
    claimedBy = get("claimed_by", String::class.java),
    claimedAt = get("claimed_at", Instant::class.java),
    startedAt = get("started_at", Instant::class.java),
    completedAt = get("completed_at", Instant::class.java),
    attempt = get("attempt", Integer::class.java)!!.toInt(),
    maxAttempts = get("max_attempts", Integer::class.java)!!.toInt(),
    lastError = get("last_error", String::class.java),
    createdAt = get("created_at", Instant::class.java)!!,
    updatedAt = get("updated_at", Instant::class.java)!!,
)

fun Row.toJobAttempt(): JobAttempt = JobAttempt(
    id = get("id", UUID::class.java)!!,
    jobId = get("job_id", UUID::class.java)!!,
    attempt = get("attempt", Integer::class.java)!!.toInt(),
    instanceId = get("instance_id", String::class.java)!!,
    startedAt = get("started_at", Instant::class.java)!!,
    finishedAt = get("finished_at", Instant::class.java),
    status = AttemptStatus.valueOf(get("status", String::class.java)!!),
    errorMessage = get("error_message", String::class.java),
    durationMs = get("duration_ms", java.lang.Long::class.java)?.toLong(),
)
