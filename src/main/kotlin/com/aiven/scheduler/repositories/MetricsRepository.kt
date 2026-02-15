package com.aiven.scheduler.repositories

import com.aiven.scheduler.dto.ExecutionTimeMetrics
import com.aiven.scheduler.dto.LastHourMetrics
import com.aiven.scheduler.dto.QueueMetrics
import kotlinx.coroutines.reactor.awaitSingle
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.stereotype.Repository

@Repository
class MetricsRepository(private val db: DatabaseClient) {

    suspend fun getMetrics(): QueueMetrics {
        val statusCounts = db.sql("""
            SELECT status, COUNT(*) as count FROM jobs GROUP BY status
        """.trimIndent())
            .map { row, _ ->
                row.get("status", String::class.java)!! to
                    row.get("count", java.lang.Long::class.java)!!.toLong()
            }
            .all()
            .collectList()
            .awaitSingle()
            .toMap()

        val lastHour = db.sql("""
            SELECT
                COUNT(*) FILTER (WHERE status = 'COMPLETED') AS completed,
                COUNT(*) FILTER (WHERE status = 'FAILED' AND attempt >= max_attempts) AS failed
            FROM jobs WHERE completed_at > now() - INTERVAL '1 hour'
        """.trimIndent())
            .map { row, _ ->
                LastHourMetrics(
                    completed = row.get("completed", java.lang.Long::class.java)?.toLong() ?: 0L,
                    failed = row.get("failed", java.lang.Long::class.java)?.toLong() ?: 0L,
                )
            }
            .one()
            .awaitSingle()

        val executionTime = db.sql("""
            SELECT
                COALESCE(percentile_cont(0.5) WITHIN GROUP (ORDER BY duration_ms), 0) AS p50_ms,
                COALESCE(percentile_cont(0.95) WITHIN GROUP (ORDER BY duration_ms), 0) AS p95_ms,
                COALESCE(AVG(duration_ms), 0) AS avg_ms,
                COUNT(*) AS total
            FROM job_attempts WHERE started_at > now() - INTERVAL '1 hour'
        """.trimIndent())
            .map { row, _ ->
                ExecutionTimeMetrics(
                    p50Ms = row.get("p50_ms", java.lang.Double::class.java)?.toLong() ?: 0L,
                    p95Ms = row.get("p95_ms", java.lang.Double::class.java)?.toLong() ?: 0L,
                    avgMs = row.get("avg_ms", java.lang.Double::class.java)?.toLong() ?: 0L,
                    totalProcessed = row.get("total", java.lang.Long::class.java)?.toLong() ?: 0L,
                )
            }
            .one()
            .awaitSingle()

        return QueueMetrics(
            queue = statusCounts,
            lastHour = lastHour,
            executionTime = executionTime,
        )
    }
}
