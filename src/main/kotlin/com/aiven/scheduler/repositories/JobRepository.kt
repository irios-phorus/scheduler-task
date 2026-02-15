package com.aiven.scheduler.repositories

import com.fasterxml.jackson.databind.ObjectMapper
import com.aiven.scheduler.dto.CreateJobRequest
import com.aiven.scheduler.model.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.reactive.asFlow
import kotlinx.coroutines.reactor.awaitSingle
import kotlinx.coroutines.reactor.awaitSingleOrNull
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.r2dbc.core.await
import org.springframework.r2dbc.core.awaitRowsUpdated
import org.springframework.r2dbc.core.awaitSingle
import org.springframework.r2dbc.core.awaitSingleOrNull
import org.springframework.r2dbc.core.flow
import org.springframework.stereotype.Repository
import java.time.Duration
import java.time.Instant
import java.util.UUID

@Repository
class JobRepository(
    private val db: DatabaseClient,
    private val objectMapper: ObjectMapper,
) {

    suspend fun create(request: CreateJobRequest): Job {
        return db.sql("""
            INSERT INTO jobs (type, payload, priority, run_at, cron_expr, max_attempts)
            VALUES (:type, :payload::jsonb, :priority, :runAt, :cronExpr, :maxAttempts)
            RETURNING *
        """.trimIndent())
            .bind("type", request.type)
            .bind("payload", objectMapper.writeValueAsString(request.payload))
            .bind("priority", request.priority)
            .bind("runAt", request.runAt ?: Instant.now())
            .bindOrNull("cronExpr", request.cronExpr, String::class.java)
            .bind("maxAttempts", request.maxAttempts)
            .map { row, _ -> row.toJob() }
            .awaitSingle()
    }

    suspend fun claimBatch(instanceId: String, batchSize: Int): List<Job> {
        return db.sql("""
            UPDATE jobs
            SET status     = 'CLAIMED',
                claimed_by = :instanceId,
                claimed_at = now(),
                updated_at = now()
            WHERE id IN (
                SELECT id FROM jobs
                WHERE status = 'PENDING'
                  AND run_at <= now()
                ORDER BY priority DESC, run_at ASC
                FOR UPDATE SKIP LOCKED
                LIMIT :batchSize
            )
            RETURNING *
        """.trimIndent())
            .bind("instanceId", instanceId)
            .bind("batchSize", batchSize)
            .map { row, _ -> row.toJob() }
            .all()
            .collectList()
            .awaitSingle()
    }

    suspend fun markRunning(jobId: UUID) {
        db.sql("""
            UPDATE jobs
            SET status = 'RUNNING', started_at = now(), updated_at = now()
            WHERE id = :id
        """.trimIndent())
            .bind("id", jobId)
            .fetch().awaitRowsUpdated()
    }

    suspend fun markCompleted(jobId: UUID) {
        db.sql("""
            UPDATE jobs
            SET status = 'COMPLETED', completed_at = now(), updated_at = now()
            WHERE id = :id
        """.trimIndent())
            .bind("id", jobId)
            .fetch().awaitRowsUpdated()
    }

    suspend fun markFailed(jobId: UUID, error: String, nextRunAt: Instant?) {
        if (nextRunAt != null) {
            db.sql("""
                UPDATE jobs
                SET status     = 'PENDING',
                    attempt    = attempt + 1,
                    last_error = :error,
                    run_at     = :nextRunAt,
                    claimed_by = NULL,
                    claimed_at = NULL,
                    started_at = NULL,
                    updated_at = now()
                WHERE id = :id
            """.trimIndent())
                .bind("id", jobId)
                .bind("error", error)
                .bind("nextRunAt", nextRunAt)
                .fetch().awaitRowsUpdated()
        } else {
            db.sql("""
                UPDATE jobs
                SET status       = 'FAILED',
                    attempt      = attempt + 1,
                    last_error   = :error,
                    completed_at = now(),
                    updated_at   = now()
                WHERE id = :id
            """.trimIndent())
                .bind("id", jobId)
                .bind("error", error)
                .fetch().awaitRowsUpdated()
        }
    }

    suspend fun recordAttempt(
        jobId: UUID,
        attempt: Int,
        instanceId: String,
        startedAt: Instant,
        finishedAt: Instant,
        status: AttemptStatus,
        errorMessage: String?,
    ) {
        val durationMs = Duration.between(startedAt, finishedAt).toMillis()
        db.sql("""
            INSERT INTO job_attempts
                (job_id, attempt, instance_id, started_at, finished_at, status, error_message, duration_ms)
            VALUES
                (:jobId, :attempt, :instanceId, :startedAt, :finishedAt, :status, :errorMessage, :durationMs)
        """.trimIndent())
            .bind("jobId", jobId)
            .bind("attempt", attempt)
            .bind("instanceId", instanceId)
            .bind("startedAt", startedAt)
            .bind("finishedAt", finishedAt)
            .bind("status", status.name)
            .bindOrNull("errorMessage", errorMessage, String::class.java)
            .bind("durationMs", durationMs)
            .fetch().awaitRowsUpdated()
    }

    suspend fun reclaimStaleJobs(timeout: Duration): Long {
        return db.sql("""
            UPDATE jobs
            SET status     = 'PENDING',
                claimed_by = NULL,
                claimed_at = NULL,
                started_at = NULL,
                updated_at = now()
            WHERE status IN ('CLAIMED', 'RUNNING')
              AND claimed_at < now() - :timeout::interval
        """.trimIndent())
            .bind("timeout", "${timeout.toSeconds()} seconds")
            .fetch().awaitRowsUpdated()
    }

    suspend fun scheduleNextCronRun(originalJob: Job, nextRunAt: Instant): Job {
        return db.sql("""
            INSERT INTO jobs (type, payload, priority, run_at, cron_expr, max_attempts)
            VALUES (:type, :payload::jsonb, :priority, :runAt, :cronExpr, :maxAttempts)
            RETURNING *
        """.trimIndent())
            .bind("type", originalJob.type)
            .bind("payload", originalJob.payload)
            .bind("priority", originalJob.priority)
            .bind("runAt", nextRunAt)
            .bind("cronExpr", originalJob.cronExpr!!)
            .bind("maxAttempts", originalJob.maxAttempts)
            .map { row, _ -> row.toJob() }
            .awaitSingle()
    }

    suspend fun findById(id: UUID): Job? {
        return db.sql("SELECT * FROM jobs WHERE id = :id")
            .bind("id", id)
            .map { row, _ -> row.toJob() }
            .awaitSingleOrNull()
    }

    fun findAll(status: JobStatus? = null, type: String? = null): Flow<Job> {
        val conditions = mutableListOf<String>()
        val bindings = mutableMapOf<String, Any>()

        status?.let {
            conditions += "status = :status"
            bindings["status"] = it.name
        }
        type?.let {
            conditions += "type = :type"
            bindings["type"] = it
        }

        val where = if (conditions.isEmpty()) "" else "WHERE ${conditions.joinToString(" AND ")}"

        var spec = db.sql("SELECT * FROM jobs $where ORDER BY created_at DESC LIMIT 100")
        bindings.forEach { (k, v) -> spec = spec.bind(k, v) }

        return spec.map { row, _ -> row.toJob() }.all().asFlow()
    }

    suspend fun findAttemptsByJobId(jobId: UUID): List<JobAttempt> {
        return db.sql("SELECT * FROM job_attempts WHERE job_id = :jobId ORDER BY attempt ASC")
            .bind("jobId", jobId)
            .map { row, _ -> row.toJobAttempt() }
            .all()
            .collectList()
            .awaitSingle()
    }

    suspend fun cancel(id: UUID): Boolean {
        val updated = db.sql("""
            UPDATE jobs SET status = 'FAILED', last_error = 'Cancelled by user', updated_at = now()
            WHERE id = :id AND status = 'PENDING'
        """.trimIndent())
            .bind("id", id)
            .fetch().awaitRowsUpdated()
        return updated > 0
    }

    suspend fun retry(id: UUID): Boolean {
        val updated = db.sql("""
            UPDATE jobs
            SET status = 'PENDING', run_at = now(), attempt = 0,
                claimed_by = NULL, claimed_at = NULL, started_at = NULL,
                completed_at = NULL, last_error = NULL, updated_at = now()
            WHERE id = :id AND status = 'FAILED'
        """.trimIndent())
            .bind("id", id)
            .fetch().awaitRowsUpdated()
        return updated > 0
    }
}
