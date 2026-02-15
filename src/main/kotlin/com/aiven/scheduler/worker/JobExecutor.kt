package com.aiven.scheduler.worker

import com.aiven.scheduler.config.InstanceId
import com.aiven.scheduler.config.PollerConfig
import com.aiven.scheduler.handler.JobHandler
import com.aiven.scheduler.model.AttemptStatus
import com.aiven.scheduler.model.Job
import com.aiven.scheduler.repositories.JobRepository
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import org.slf4j.LoggerFactory
import org.springframework.scheduling.support.CronExpression
import org.springframework.stereotype.Service
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import kotlin.coroutines.cancellation.CancellationException

@Service
class JobExecutor(
    private val repository: JobRepository,
    handlers: List<JobHandler>,
    private val instanceId: InstanceId,
    private val config: PollerConfig,
    private val retryPolicy: RetryPolicy,
) {
    private val logger = LoggerFactory.getLogger(javaClass)
    private val handlerMap: Map<String, JobHandler> = handlers.associateBy { it.type }

    init {
        logger.info("Registered job handlers: ${handlerMap.keys}")
    }

    suspend fun execute(job: Job) {
        val handler = handlerMap[job.type]
        if (handler == null) {
            logger.error("No handler for job type '${job.type}' [jobId=${job.id}]")
            repository.markFailed(job.id, "No handler registered for type: ${job.type}", null)
            return
        }

        val startedAt = Instant.now()
        repository.markRunning(job.id)

        try {
            withTimeout(config.jobExecutionTimeout.toMillis()) {
                handler.execute(job.payload)
            }
            val finishedAt = Instant.now()

            repository.markCompleted(job.id)
            repository.recordAttempt(
                jobId = job.id,
                attempt = job.attempt + 1,
                instanceId = instanceId.value,
                startedAt = startedAt,
                finishedAt = finishedAt,
                status = AttemptStatus.COMPLETED,
                errorMessage = null,
            )

            scheduleCronIfNeeded(job)

            logger.info(
                "Job completed [jobId=${job.id}, type=${job.type}, " +
                    "duration=${Duration.between(startedAt, finishedAt).toMillis()}ms]"
            )
        } catch (e: TimeoutCancellationException) {
            val finishedAt = Instant.now()
            val errorMsg = "Job execution timed out after ${config.jobExecutionTimeout.toSeconds()}s"
            val nextAttempt = job.attempt + 1

            val nextRunAt = if (nextAttempt < job.maxAttempts) {
                Instant.now() + retryPolicy.nextDelay(nextAttempt)
            } else {
                null
            }

            repository.markFailed(job.id, errorMsg, nextRunAt)
            repository.recordAttempt(
                jobId = job.id,
                attempt = nextAttempt,
                instanceId = instanceId.value,
                startedAt = startedAt,
                finishedAt = finishedAt,
                status = AttemptStatus.FAILED,
                errorMessage = errorMsg,
            )

            if (nextRunAt != null) {
                logger.warn("Job timed out, will retry [jobId=${job.id}, attempt=$nextAttempt, nextRunAt=$nextRunAt]")
            } else {
                logger.error("Job permanently failed due to timeout [jobId=${job.id}, attempts=$nextAttempt]")
                scheduleCronIfNeeded(job)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val finishedAt = Instant.now()
            val errorMsg = "${e.javaClass.simpleName}: ${e.message}"
            val nextAttempt = job.attempt + 1

            val nextRunAt = if (nextAttempt < job.maxAttempts) {
                Instant.now() + retryPolicy.nextDelay(nextAttempt)
            } else {
                null
            }

            repository.markFailed(job.id, errorMsg, nextRunAt)
            repository.recordAttempt(
                jobId = job.id,
                attempt = nextAttempt,
                instanceId = instanceId.value,
                startedAt = startedAt,
                finishedAt = finishedAt,
                status = AttemptStatus.FAILED,
                errorMessage = errorMsg,
            )

            if (nextRunAt != null) {
                logger.warn(
                    "Job failed, will retry [jobId=${job.id}, attempt=$nextAttempt, " +
                        "nextRunAt=$nextRunAt]", e
                )
            } else {
                logger.error("Job permanently failed [jobId=${job.id}, attempts=$nextAttempt]", e)
                scheduleCronIfNeeded(job)
            }
        }
    }

    private suspend fun scheduleCronIfNeeded(job: Job) {
        val cronExpr = job.cronExpr ?: return
        try {
            val nextRun = CronExpression.parse(cronExpr)
                .next(Instant.now().atZone(ZoneOffset.UTC))
                ?: return

            repository.scheduleNextCronRun(job, nextRun.toInstant())
            logger.info("Scheduled next cron run [jobId=${job.id}, type=${job.type}, nextRunAt=$nextRun]")
        } catch (e: Exception) {
            logger.error("Failed to schedule next cron run [jobId=${job.id}]", e)
        }
    }
}
