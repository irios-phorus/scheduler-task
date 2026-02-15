package com.aiven.scheduler.worker

import com.aiven.scheduler.config.PollerConfig
import com.aiven.scheduler.config.InstanceId
import com.aiven.scheduler.model.Job as JobModel
import com.aiven.scheduler.repositories.JobRepository
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.slf4j.LoggerFactory
import org.springframework.context.SmartLifecycle
import org.springframework.stereotype.Service
import kotlin.coroutines.cancellation.CancellationException

@Service
class JobPoller(
    private val repository: JobRepository,
    private val executor: JobExecutor,
    private val config: PollerConfig,
    private val instanceId: InstanceId,
) : SmartLifecycle {

    private val logger = LoggerFactory.getLogger(javaClass)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var pollerJob: Job? = null
    private var running = false

    override fun start() {
        running = true
        pollerJob = scope.launch {
            logger.info("Poller started [instance=${instanceId.value}, batchSize=${config.batchSize}]")
            pollLoop()
        }
    }

    override fun stop() {
        running = false
        pollerJob?.cancel()
        scope.cancel()
    }

    override fun isRunning() = running

    private suspend fun pollLoop() {
        var pollInterval = config.minInterval.toMillis()

        while (currentCoroutineContext().isActive) {
            try {
                val claimed = repository.claimBatch(
                    instanceId = instanceId.value,
                    batchSize = config.batchSize,
                )

                if (claimed.isNotEmpty()) {
                    logger.debug("Claimed ${claimed.size} jobs")
                    executeBatch(claimed)
                    pollInterval = config.minInterval.toMillis()
                } else {
                    pollInterval = minOf(pollInterval * 2, config.maxInterval.toMillis())
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.error("Poll cycle failed, backing off", e)
                pollInterval = config.maxInterval.toMillis()
            }

            delay(pollInterval)
        }
    }

    private suspend fun executeBatch(jobs: List<JobModel>) {
        supervisorScope {
            val semaphore = Semaphore(config.maxConcurrency)
            jobs.forEach { job ->
                launch {
                    semaphore.withPermit {
                        executor.execute(job)
                    }
                }
            }
        }
    }
}
