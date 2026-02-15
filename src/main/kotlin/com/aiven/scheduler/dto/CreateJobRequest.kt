package com.aiven.scheduler.dto

import java.time.Instant

data class CreateJobRequest(
    val type: String,
    val payload: Map<String, Any?> = emptyMap(),
    val priority: Int = 0,
    val runAt: Instant? = null,
    val cronExpr: String? = null,
    val maxAttempts: Int = 5,
)
