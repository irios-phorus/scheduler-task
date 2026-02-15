package com.aiven.scheduler.dto

import com.aiven.scheduler.model.Job
import com.aiven.scheduler.model.JobAttempt

data class JobDetail(
    val job: Job,
    val attempts: List<JobAttempt>,
)
