package com.aiven.scheduler.dto

data class JobDetailResponse(
    val job: JobResponse,
    val attempts: List<JobAttemptResponse>,
) {
    companion object {
        fun from(detail: JobDetail) = JobDetailResponse(
            job = JobResponse.from(detail.job),
            attempts = detail.attempts.map { JobAttemptResponse.from(it) },
        )
    }
}
