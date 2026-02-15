package com.aiven.scheduler.service

import com.aiven.scheduler.dto.CreateJobRequest
import com.aiven.scheduler.dto.JobDetail
import com.aiven.scheduler.model.*
import com.aiven.scheduler.repositories.JobRepository
import kotlinx.coroutines.flow.Flow
import org.slf4j.LoggerFactory
import org.springframework.scheduling.support.CronExpression
import org.springframework.stereotype.Service
import java.util.UUID

@Service
class JobService(
    private val repository: JobRepository,
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    suspend fun enqueue(request: CreateJobRequest): Job {
        request.cronExpr?.let {
            try {
                CronExpression.parse(it)
            } catch (e: IllegalArgumentException) {
                throw IllegalArgumentException("Invalid cron expression '$it': ${e.message}")
            }
        }

        val job = repository.create(request)
        logger.info("Job enqueued [jobId=${job.id}, type=${job.type}, runAt=${job.runAt}]")
        return job
    }

    suspend fun getById(id: UUID): JobDetail {
        val job = repository.findById(id)
            ?: throw NoSuchElementException("Job not found: $id")
        val attempts = repository.findAttemptsByJobId(id)
        return JobDetail(job, attempts)
    }

    fun listJobs(status: JobStatus?, type: String?): Flow<Job> {
        return repository.findAll(status, type)
    }

    suspend fun retry(id: UUID) {
        val success = repository.retry(id)
        if (!success) {
            throw IllegalArgumentException("Job not found or not in FAILED status")
        }
    }

    suspend fun cancel(id: UUID) {
        val success = repository.cancel(id)
        if (!success) {
            throw IllegalArgumentException("Job not found or not in PENDING status")
        }
    }
}
