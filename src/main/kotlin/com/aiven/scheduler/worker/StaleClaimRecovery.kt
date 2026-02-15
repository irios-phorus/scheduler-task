package com.aiven.scheduler.worker

import com.aiven.scheduler.config.PollerConfig
import com.aiven.scheduler.repositories.JobRepository
import kotlinx.coroutines.*
import org.slf4j.LoggerFactory
import org.springframework.context.SmartLifecycle
import org.springframework.stereotype.Service
import kotlin.coroutines.cancellation.CancellationException

@Service
class StaleClaimRecovery(
    private val repository: JobRepository,
    private val config: PollerConfig,
) : SmartLifecycle {

    private val logger = LoggerFactory.getLogger(javaClass)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var recoveryJob: Job? = null
    private var running = false

    override fun start() {
        running = true
        recoveryJob = scope.launch {
            logger.info("Stale claim recovery started [timeout=${config.staleTimeout}]")
            while (isActive) {
                try {
                    val reclaimed = repository.reclaimStaleJobs(config.staleTimeout)
                    if (reclaimed > 0) {
                        logger.warn("Reclaimed $reclaimed stale jobs")
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    logger.error("Stale claim recovery failed", e)
                }
                delay(config.staleCheckInterval.toMillis())
            }
        }
    }

    override fun stop() {
        running = false
        recoveryJob?.cancel()
        scope.cancel()
    }

    override fun isRunning() = running
}
