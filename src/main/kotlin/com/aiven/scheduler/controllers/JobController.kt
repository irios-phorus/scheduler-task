package com.aiven.scheduler.controllers

import com.aiven.scheduler.dto.JobDetailResponse
import com.aiven.scheduler.dto.JobResponse
import com.aiven.scheduler.dto.CreateJobRequest
import com.aiven.scheduler.model.JobStatus
import com.aiven.scheduler.service.JobService
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.toList
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.*
import java.util.UUID

@RestController
@RequestMapping("/api/jobs")
class JobController(private val jobService: JobService) {

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    suspend fun create(@RequestBody request: CreateJobRequest): JobResponse =
        jobService.enqueue(request).let { JobResponse.from(it) }

    @GetMapping
    @ResponseStatus(HttpStatus.OK)
    suspend fun list(
        @RequestParam(required = false) status: JobStatus?,
        @RequestParam(required = false) type: String?,
    ): List<JobResponse> = jobService.listJobs(status, type).map { JobResponse.from(it) }.toList()

    @GetMapping("/{id}")
    @ResponseStatus(HttpStatus.OK)
    suspend fun getById(@PathVariable id: UUID): JobDetailResponse =
        JobDetailResponse.from(jobService.getById(id))

    @PostMapping("/{id}/retry")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    suspend fun retry(@PathVariable id: UUID) =
        jobService.retry(id)

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    suspend fun cancel(@PathVariable id: UUID) =
        jobService.cancel(id)
}
