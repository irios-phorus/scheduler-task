# Distributed job queue and scheduler
<i><b>~ PostgreSQL backed distributed job queue with scheduling, retries, and priority support</b></i>

A distributed job queue and scheduler built with Kotlin and Spring Boot WebFlux.  
The system provides job processing with priority scheduling, automatic retries with an exponential backoff,
recurring job support via cron expressions, and horizontal scalability through PostgreSQL coordinated service instances.

### Notes

> **Raw SQL**: Every SQL query is handwritten using Spring's DatabaseClient.
This provides full visibility into database operations and removes ORM complexity while maintaining a reactive, non-blocking database access.

> **PostgreSQL usage**: Multiple service instances coordinate job claiming exclusively through PostgreSQL using `FOR UPDATE SKIP LOCKED`.
This removes the need for additional coordination infrastructure while providing an atomic, contention-free job distribution.

> **Testing**: The system includes unit tests with MockK and BDD integration tests using Cucumber with Testcontainers,
running against real PostgreSQL instances.

> **Reactive stack**: Built entirely with Spring WebFlux and Kotlin coroutines,
providing non-blocking I/O from HTTP request handling through database access.

## Table of contents

1. [Design Decisions](#design-decisions)
2. [Features](#features)
3. [Architecture Overview](#architecture-overview)
4. [Job Lifecycle and State Management](#job-lifecycle-and-state-management)
5. [Job Claiming Mechanism](#job-claiming-mechanism)
6. [Retry Policy and Failure Handling](#retry-policy-and-failure-handling)
7. [Worker Components](#worker-components)
8. [Database Schema](#database-schema)
9. [Getting Started](#getting-started)
10. [API Reference](#api-reference)
11. [Testing](#testing)
12. [Production Considerations](#production-considerations)

***

## Design decisions

This section addresses some of the technology choices in the project.
The main design goal is maintainability, and every decision was made to prioritize clarity, testability, and production readiness.

<details>
<summary><b>Why Kotlin and Spring Boot?</b></summary>

Other technologies and frameworks exist, and simpler frameworks exist in the Kotlin ecosystem.
So, why Spring Boot was chosen over the alternatives?

Some of the reasons are:
1. Compile time safety matters for distributed systems. A job queue processes thousands of jobs,
so we want to avoid runtime errors from typos or type mismatches. Kotlin catches these at compile time.
2. True parallelism for CPU bound handlers. Kotlin coroutines dispatch to a thread pool, utilizing all cores for parallel processing.
3. Production infrastructure included. Spring Boot Actuator provides health checks, metrics, environment info, and graceful shutdown.
4. Battle tested at scale. Spring powers backends at Netflix, Amazon, and many other companies.
5. To be honest, this is also one of the stacks where I have the strongest experience and expertise.

**But, why not using a simpler Kotlin framework, like Ktor?**

Ktor is JetBrains' Kotlin native web framework. It's lightweight and also natively supports non-blocking I/O.
It also has a smaller framework size, startup time, is usually more performant and has a smaller memory footprint. What's the catch then?

The catch is that Ktor, as other similar frameworks, requires more manual work to reach production readiness:

1. **Manual dependency injection**: Ktor doesn't include DI out of the box.
You need to add and configure Koin/Kodein manually, while Spring Boot provides mature auto-wiring.
2. **No auto-configuration**: Spring Boot automatically configures databases, security, metrics, and health checks.
With Ktor, you must manually set up each component.
3. **Smaller ecosystem**: Ktor is newer with fewer third-party integrations. Spring Boot has well-established libraries for production needs.
4. **Built-in production features**: Spring Boot Actuator provides health checks, metrics, graceful shutdown,
and environment info out of the box.
Ktor requires assembling these from separate plugins.
5. **Talent pool**: It's easier to hire developers with strong Spring Boot experience. Ktor expertise is less common in the market.

</details>

<details>
<summary><b>Why reactive (WebFlux, R2DBC, Coroutines)?</b></summary>

The reactive stack might appear complex at first glance, but with Kotlin coroutines it's actually quite straightforward.

Kotlin coroutines avoid nested callbacks and make asynchronous code look sequential.
The `suspend` keyword is the main visible difference from blocking code, yet it enables:

- Non-blocking I/O from HTTP layer through database access
- Better resource utilization under load (no thread per request)
- Simpler concurrency model than managing thread pools manually
- Structured concurrency with clear cancellation and error propagation

For a distributed job queue that handles concurrent instances and parallel job execution, these properties matter.

</details>

<details>
<summary><b>Why BDD tests with Cucumber?</b></summary>

The exercise requires automated tests. Cucumber BDD tests provide:

- Requirements traceability: each scenario maps directly to a system requirement
- Living documentation: feature files describe behavior in plain English
- End to end verification: tests run against real PostgreSQL via Testcontainers
- Regression safety: changes that break requirements fail specific, named scenarios
- Consistent integration testing: enforces a standardized approach to integration testing across the team

</details>

***

## Features

<details>
<summary><b>Core job processing</b></summary>

**Job enqueue and management**

The system provides a complete REST API for job lifecycle management.
Jobs can be created as one-time tasks or recurring jobs using standard cron expressions.
Each job carries a JSON payload that gets passed to the appropriate handler during execution.

**Priority based scheduling**

Jobs support configurable priority levels.
When multiple jobs are due for execution, the system selects them based on priority (descending)
and then by scheduled time (ascending, FIFO within the same priority).
This ensures that critical jobs get processed first while maintaining fair ordering among jobs of equal importance.

**Concurrent instance coordination**

Multiple service instances can run simultaneously, each claiming and processing jobs independently.
The PostgreSQL `FOR UPDATE SKIP LOCKED` mechanism ensures that each job is claimed by exactly one instance
without blocking or contention between instances.
This enables horizontal scaling by simply running additional service instances.

**Bounded concurrency**

Each service instance limits concurrent job execution using a semaphore.
This prevents any single instance from becoming overwhelmed and ensures predictable resource usage regardless of queue depth.

</details>

<details>
<summary><b>Reliability and fault tolerance</b></summary>

**Automatic retry with exponential backoff**

Failed jobs are automatically rescheduled for a retry with exponentially increasing delays.
Each retry adds jitter (a randomized offset) to prevent thundering herd problems when many jobs fail simultaneously.
The maximum retry count is configurable per job.

**Stale claim recovery**

A background process periodically scans for jobs that were claimed but never completed
(due to instance crashes, network issues, or other failures).
These stale jobs are automatically released back to the pending queue for processing by healthy instances.

**Execution history**

Every job execution attempt is recorded with timestamps, duration, status, and any error messages.
This provides full visibility into the job processing history for debugging and auditing purposes.

**Graceful shutdown**

Service instances implement Spring's SmartLifecycle interface,
ensuring that in-flight jobs complete gracefully during shutdown rather than being abandoned mid-execution.

</details>

<details>
<summary><b>Observability</b></summary>

**Queue metrics**

The metrics endpoint provides real-time statistics including job counts by status,
completion and failure rates for the last hour, and execution time percentiles (p50, p95, average).
This enables monitoring queue health and identifying performance issues.

**Logging**

All job operations include structured log entries with job ID, type, instance ID, and duration.

**Monitoring endpoints**

Spring Boot Actuator provides endpoints on a separate management port (8081):
- `/actuator/health` - Liveness and readiness probes
- `/actuator/info` - Application build and environment information
- `/actuator/metrics` - JVM and application metrics via Micrometer
- `/actuator/prometheus` - Metrics in Prometheus format for scraping

</details>

<details>
<summary><b>Sample job handlers</b></summary>

The system includes three sample handlers demonstrating different job patterns:

**LogHandler**

The simplest handler that logs the message field from the job payload. Useful for testing and demonstrating the basic job flow.

**SimulatedWorkHandler**

Simulates work by sleeping for a configurable duration and optionally failing.
Useful for testing retry behavior, concurrency limits, and priority ordering.

**HttpCallbackHandler**

Makes an HTTP POST request to a URL specified in the payload.
Demonstrates integration patterns where job completion triggers external systems.

</details>

## Architecture overview

The system follows a layered architecture with a clear separation between HTTP handling, business logic, and data access:

```mermaid
flowchart TD
    subgraph CLIENTS ["Client Applications"]
        REST[REST API Clients]
    end

    subgraph API ["API Layer"]
        JOB_CTRL[Job Controller]
        METRICS_CTRL[Metrics Controller]
    end

    subgraph SERVICES ["Service Layer"]
        JOB_SVC[Job Service]
        METRICS_SVC[Metrics Service]
    end

    subgraph WORKERS ["Worker Components"]
        POLLER[Job Poller]
        EXECUTOR[Job Executor]
        RECOVERY[Stale Claim Recovery]
    end

    subgraph HANDLERS ["Job Handlers"]
        LOG_H[Log Handler]
        SIM_H[Simulated Work Handler]
        HTTP_H[HTTP Callback Handler]
    end

    subgraph DATA ["Data Layer"]
        JOB_REPO[Job Repository]
        METRICS_REPO[Metrics Repository]
    end

    subgraph INFRA ["Infrastructure"]
        DB[(PostgreSQL)]
    end

    REST --> JOB_CTRL
    REST --> METRICS_CTRL
    JOB_CTRL --> JOB_SVC
    METRICS_CTRL --> METRICS_SVC
    JOB_SVC --> JOB_REPO
    METRICS_SVC --> METRICS_REPO
    
    POLLER --> JOB_REPO
    POLLER --> EXECUTOR
    EXECUTOR --> LOG_H
    EXECUTOR --> SIM_H
    EXECUTOR --> HTTP_H
    EXECUTOR --> JOB_REPO
    RECOVERY --> JOB_REPO
    
    JOB_REPO --> DB
    METRICS_REPO --> DB

    classDef api fill:#e3f2fd,stroke:#1565c0,color:#000
    classDef service fill:#f3e5f5,stroke:#6a1b9a,color:#000
    classDef worker fill:#e8f5e8,stroke:#2e7d32,color:#000
    classDef handler fill:#fff3e0,stroke:#ef6c00,color:#000
    classDef data fill:#fce4ec,stroke:#ad1457,color:#000
    classDef infra fill:#f5f5f5,stroke:#424242,color:#000

    class JOB_CTRL,METRICS_CTRL api
    class JOB_SVC,METRICS_SVC service
    class POLLER,EXECUTOR,RECOVERY worker
    class LOG_H,SIM_H,HTTP_H handler
    class JOB_REPO,METRICS_REPO data
    class DB infra
```

<details>
<summary><b>Component responsibilities</b></summary>

**API layer**

The REST controllers handle HTTP request/response mapping and delegate to services.
JobController manages job CRUD operations while MetricsController exposes queue statistics and health checks.

**Service layer**

JobService handles job lifecycle operations including creation, cron expression validation, listing, retry, and cancellation.
MetricsService provides queue statistics by aggregating data from the metrics repository.
Both services orchestrate repository operations and enforce business rules.

**Worker components**

Two background coroutines run within each service instance:

The job poller continuously claims batches of due jobs and calls the executor to process them.
It implements adaptive polling, reducing poll frequency when the queue is empty to minimize database load.
The executor runs jobs through the appropriate handler, records results, schedules retries, and handles cron rescheduling.

The stale claim recovery process periodically identifies jobs that were claimed but never completed and releases them for reprocessing.

**Data layer**

JobRepository handles all job-related database operations (CRUD, claiming, status updates).
MetricsRepository executes aggregation queries for queue statistics and execution time percentiles.
Both repositories use raw SQL with Spring's reactive DatabaseClient and row mappers to convert results to domain objects.
All database access is non-blocking through R2DBC.

</details>

## Job lifecycle and state management

Jobs transition through a defined set of states during their lifecycle:

```mermaid
flowchart TD
    START([Start]) --> PENDING[<b>PENDING</b><br/>Awaiting pickup]
    
    PENDING --> CLAIMED[<b>CLAIMED</b><br/>Reserved by instance]
    PENDING --> FAILED[<b>FAILED</b><br/>Terminal failure]
    
    CLAIMED --> RUNNING[<b>RUNNING</b><br/>Handler executing]
    CLAIMED --> PENDING
    
    RUNNING --> COMPLETED[<b>COMPLETED</b><br/>Successfully processed]
    RUNNING --> PENDING
    RUNNING --> FAILED
    
    COMPLETED --> PENDING
    COMPLETED --> END([End])
    FAILED --> END

    classDef start fill:#e3f2fd,stroke:#1565c0,color:#000
    classDef pending fill:#f3e5f5,stroke:#6a1b9a,color:#000
    classDef active fill:#e8f5e8,stroke:#2e7d32,color:#000
    classDef success fill:#fff3e0,stroke:#ef6c00,color:#000
    classDef failure fill:#fce4ec,stroke:#ad1457,color:#000

    class START,END start
    class PENDING,CLAIMED pending
    class RUNNING active
    class COMPLETED success
    class FAILED failure
```

<details>
<summary><b>State descriptions</b></summary>

**PENDING**

The initial state for all jobs. Jobs remain pending until an instance claims them for processing.
The poller selects pending jobs ordered by priority and scheduled time.

**CLAIMED**

An instance has reserved the job for execution. The claiming instance ID and timestamp are recorded.
If the instance fails to complete the job within the stale timeout, recovery will return it to pending.

**RUNNING**

The job is being processed by its handler.
This state exists between claim and completion to distinguish jobs being processed from those waiting to start.
If the handler fails and hasn't exceeded the max attempts, the executor schedules a retry with an exponential backoff.
The retry updates the same job to PENDING status with an incremented attempt count and a delayed run time.

**COMPLETED**

The handler finished successfully. For recurring jobs with cron expressions, a new pending job is created with the next scheduled time.
For one-time jobs, this is a terminal state.

**FAILED**

The job exceeded its maximum retry attempts, or was cancelled by the user before being claimed.
The last error message is preserved for debugging.
This is a terminal state requiring manual intervention (retry endpoint) to reprocess.

</details>

## Job claiming mechanism

The job claiming query coordinates how multiple instances process jobs without conflicts:

```mermaid
sequenceDiagram
    participant I1 as Instance 1
    participant I2 as Instance 2
    participant DB as PostgreSQL

    Note over I1,DB: Multiple instances poll simultaneously
    
    I1->>DB: UPDATE ... FOR UPDATE SKIP LOCKED
    I2->>DB: UPDATE ... FOR UPDATE SKIP LOCKED
    
    Note over DB: PostgreSQL locks rows for I1
    Note over DB: I2 skips locked rows
    
    DB-->>I1: Returns jobs A, B, C
    DB-->>I2: Returns jobs D, E, F
    
    Note over I1,I2: Each instance processes different jobs
```

<details>
<summary><b>Why we use FOR UPDATE SKIP LOCKED</b></summary>

The query combines selection and locking in one atomic operation:
- `FOR UPDATE` locks selected rows
- `SKIP LOCKED` skips rows already locked by other instances (no blocking)
- The UPDATE immediately marks jobs as CLAIMED with the instance ID
- RETURNING provides the claimed jobs back in the same call

This means concurrent instances never contend for the same rows. Each gets different jobs.

This approach provides several advantages over the alternatives:
- **Advisory locks**: PostgreSQL's `pg_advisory_lock()` functions take 64-bit integer keys. Using UUIDs would 
require hashing them to integers, risking collisions. They also don't survive connection pool recycling and 
can't batch multiple jobs in one call.
- **Optimistic locking**: Requires adding a version column to track updates. Each instance would SELECT the job, then 
UPDATE with `WHERE version = X`. When two instances read the same job, one UPDATE fails and must retry the whole flow.

</details>

## Retry policy and failure handling

When a job handler throws an exception, the system determines whether to retry based on the attempt count:

```mermaid
flowchart TD
    START[Handler Throws Exception] --> CHECK{Attempts < Max?}
    
    CHECK -->|Yes| CALC[Calculate Backoff Delay]
    CALC --> JITTER[Apply Random Jitter]
    JITTER --> SCHEDULE[Schedule Retry]
    SCHEDULE --> PENDING[Return to PENDING]
    
    CHECK -->|No| TERMINAL[Mark as FAILED]
    TERMINAL --> RECORD[Record Final Error]
    
    PENDING --> LOG1[Log Retry Scheduled]
    RECORD --> LOG2[Log Terminal Failure]
```

<details>
<summary><b>Exponential backoff with jitter</b></summary>

The retry delay follows the formula: `baseDelay * 2^(attempt-1) * (1 + jitter)`

Starting from a base delay, each subsequent retry doubles the wait time.
A random jitter factor between -20% and +20% is applied to spread out retries when many jobs fail at the same time.

The delay is capped at a maximum value to prevent extremely long waits for jobs with many retry attempts.

**Why jitter matters**

When jobs fail, they get rescheduled with `run_at = Instant.now() + delay`.
The poller picks up jobs where `run_at <= now()`.

If many jobs fail at the same moment (e.g., external service down), without jitter they all get the same `run_at` value.
The poller would then pick them all up in one batch and hammer the service again.

Jitter adds a random +-20% offset to each delay. This spreads `run_at` values across a time window,
so the poller picks up jobs gradually across multiple poll cycles instead of one massive batch.

</details>

## Worker components

Each service instance runs two background coroutines: JobPoller and StaleClaimRecovery.

```mermaid
flowchart LR
    subgraph INSTANCE ["Service Instance"]
        subgraph POLLER ["Job Poller"]
            P1[Poll for Jobs]
            P2[Claim Batch]
            P3[Dispatch to Executor]
            P4[Adaptive Sleep]
            P1 --> P2 --> P3 --> P4 --> P1
        end
        
        subgraph EXECUTOR ["Job Executor"]
            E1[Receive Job]
            E2[Find Handler]
            E3[Execute Handler]
            E4[Record Result]
            E1 --> E2 --> E3 --> E4
        end
        
        subgraph RECOVERY ["Stale Recovery"]
            R1[Sleep Interval]
            R2[Find Stale Claims]
            R3[Release to Pending]
            R1 --> R2 --> R3 --> R1
        end
        
        P3 -.-> E1
    end
```

<details>
<summary><b>Job poller</b></summary>

The poller runs in a continuous loop, claiming batches of due jobs and dispatching them for execution.
It implements adaptive polling to balance responsiveness with database efficiency.

When jobs are available, the poller uses the minimum poll interval for rapid pickup.
When no jobs are found, it gradually increases the interval up to the maximum, reducing database load during quiet periods.
Finding jobs again resets to the minimum interval.

A semaphore limits concurrent job execution within the instance.
The poller only claims new jobs when execution slots are available, preventing memory exhaustion under heavy load.

</details>

<details>
<summary><b>Job executor</b></summary>

The executor receives claimed jobs and runs them through the appropriate handler.
Handlers are registered by type name, allowing an easy addition of new job types by implementing the JobHandler interface.

After handler completion (success or failure), the executor:

1. Records the attempt with timing and status information
2. Updates the job status based on the outcome
3. For successful cron jobs, schedules the next occurrence
4. For failures within retry limits, calculates and schedules the retry

**Fault-tolerant batch processing**

The poller uses Kotlin coroutines' `supervisorScope` to ensure that individual job failures don't affect other jobs in the same batch.
When multiple jobs execute concurrently, one failing job would cancel all other jobs in the batch.
With supervisorScope, each job runs independently and failures are isolated.

</details>

<details>
<summary><b>Stale claim recovery</b></summary>

The recovery process identifies jobs that were claimed but never completed.
This handles scenarios where instances crash, lose network connectivity, or are forcefully terminated.

Jobs are considered stale when they remain in CLAIMED or RUNNING status beyond the configured timeout.
The recovery process updates these jobs back to PENDING status, making them available for other instances to claim.

</details>

<details>
<summary><b>Job execution timeout</b></summary>

Each job execution is bounded by a configurable timeout (`jobExecutionTimeout`).
If a handler takes longer than this timeout, the job is marked as failed and can be retried according to the retry policy.

**Note that:** `jobExecutionTimeout` must be less than `staleTimeout` to prevent race conditions.
This is enforced at startup, so the application will fail to start if the configuration is invalid.
If a job execution could exceed the stale timeout, two instances might process the same job simultaneously:

1. Instance A claims job, starts executing
2. Stale recovery runs, sees job is "stale" (claimed > 5 min ago)
3. Stale recovery resets job to PENDING
4. Instance B claims and executes the same job
5. Now both A and B are running the same job

By enforcing `jobExecutionTimeout < staleTimeout`, jobs will timeout and fail before they can be reclaimed,
preventing duplicate execution.

</details>

## Database schema

The system uses two tables: `jobs` for the primary job data and `job_attempts` for the execution history.

```mermaid
erDiagram
    jobs ||--o{ job_attempts : "has many"
    
    jobs {
        UUID id PK
        TEXT type
        JSONB payload
        INT priority
        TEXT status
        TIMESTAMPTZ run_at
        TEXT cron_expr
        TEXT claimed_by
        TIMESTAMPTZ claimed_at
        TIMESTAMPTZ started_at
        TIMESTAMPTZ completed_at
        INT attempt
        INT max_attempts
        TEXT last_error
        TIMESTAMPTZ created_at
        TIMESTAMPTZ updated_at
    }
    
    job_attempts {
        UUID id PK
        UUID job_id FK
        INT attempt
        TEXT instance_id
        TIMESTAMPTZ started_at
        TIMESTAMPTZ finished_at
        TEXT status
        TEXT error_message
        BIGINT duration_ms
    }
```

<details>
<summary><b>Schema design decisions</b></summary>

**Partial index for pending jobs**

The index `idx_jobs_runnable` is a partial index covering only PENDING jobs.
This keeps the index small and fast regardless of how many completed or failed jobs accumulate in the table.

**JSONB for payload**

Using JSONB allows for varied job payloads while supporting queries on payload fields if needed.

**TEXT for status**

While PostgreSQL ENUM types provide database-level validation, they complicate migrations when adding new statuses.
TEXT with application-level enums provides the same safety without this complexity.

**Separate attempts table**

Storing each attempt as a separate row enables detailed history queries
and prevents the jobs table from growing too much.

</details>

## Getting started

### Prerequisites

The system requires Java 21 or higher and Docker for running PostgreSQL during development and testing.

### Installation

Clone the repository and start everything with Docker Compose:

```bash
git clone <repository_url>
cd <project>

docker-compose up
```

This starts both PostgreSQL and the application. The database schema is created automatically on first start.
The application is available at http://localhost:8080.

For development without Docker (requires local PostgreSQL):

```bash
DB_HOST=localhost DB_NAME=scheduler DB_USER=postgres DB_PASSWORD=postgres FLYWAY_ENABLED=true ./gradlew bootRun
```

### Creating your first job

Create a simple log job to verify the system is working:

```bash
curl -X POST http://localhost:8080/api/jobs \
  -H 'Content-Type: application/json' \
  -d '{"type":"log","payload":{"message":"Processing scheduled task"}}'
```

Check the application logs to see the job being processed, then verify completion:

```bash
curl http://localhost:8080/api/jobs
```

## API reference

<details>
<summary><b>Job management endpoints</b></summary>

**Create job**

`POST /api/jobs`

Creates a new job and returns the created job object.
The job begins in PENDING status and will be picked up by the next available instance.

Request body fields:
- `type` (required): Handler type name
- `payload` (optional): JSON object passed to the handler
- `priority` (optional): Higher values processed first
- `maxAttempts` (optional): Maximum retry count
- `cronExpr` (optional): Cron expression for recurring jobs
- `runAt` (optional): ISO 8601 timestamp for delayed execution

**How `cronExpr` and `runAt` work together:**

For recurring jobs, these fields have a specific relationship:

- **`runAt`**: When the **first** execution should occur
- **`cronExpr`**: How to schedule **subsequent** executions after the first one completes

**List jobs**

`GET /api/jobs`

Returns all jobs, optionally filtered by the status and/or type query parameters.

**Get job detail**

`GET /api/jobs/{id}`

Returns the job with its complete attempt history.

**Retry failed job**

`POST /api/jobs/{id}/retry`

Resets a failed job to pending status for reprocessing.

**Cancel pending job**

`DELETE /api/jobs/{id}`

Cancels a pending job. Returns error if the job is already claimed or completed.

> **Note:** This endpoint goes beyond exercise requirements.
It was added as a natural complement to job management operations,
allowing users to cancel jobs that are no longer needed before they are processed.

</details>

<details>
<summary><b>Observability endpoints</b></summary>

**Queue metrics**

`GET /api/metrics`

Returns queue statistics including job counts by status, last hour completion/failure counts,
and execution time percentiles.

</details>

<details>
<summary><b>Actuator endpoints (on port 8081)</b></summary>

Spring Boot Actuator endpoints are exposed on a separate management port
for Kubernetes probes and Prometheus scraping.

| Endpoint | Description |
|----------|-------------|
| `GET /actuator/health` | Overall health status |
| `GET /actuator/health/liveness` | Kubernetes liveness probe |
| `GET /actuator/health/readiness` | Kubernetes readiness probe |
| `GET /actuator/metrics` | Micrometer metrics |
| `GET /actuator/prometheus` | Prometheus format metrics |
| `GET /actuator/info` | Application info |

> **Note:** These endpoints go beyond exercise requirements.
The exercise-required metrics are served via `/api/metrics` which computes statistics from persisted job execution data in PostgreSQL.

</details>

## Testing

The project includes unit and integration tests. Docker is required for integration tests.

```bash
# Run all tests
./gradlew test

# Run only unit tests
./gradlew unitTest

# Run only integration tests
./gradlew integrationTest
```

<details>
<summary><b>Unit tests</b></summary>

Unit tests verify individual components in isolation using MockK for mocking dependencies.

**Service layer testing**

The JobService tests verify job creation, cron expression validation, listing with filters, and retry/cancel operations.
Each test mocks the repository layer to focus on service logic.

**Handler testing**

Each handler has dedicated tests verifying payload parsing, execution behavior, and error handling.
The SimulatedWorkHandler tests verify both success and intentional failure paths.
HttpCallbackHandler tests use WireMock to verify real HTTP callback requests without external dependencies.

**Worker testing**

JobExecutor tests verify handler dispatch, success and failure recording, retry scheduling, and cron rescheduling.
RetryPolicy tests verify exponential backoff calculations, jitter application, and boundary conditions.

</details>

<details>
<summary><b>Integration tests</b></summary>

Integration tests use Cucumber with Gherkin syntax to verify complete workflows against a real PostgreSQL database.
Testcontainers automatically starts and manages the database container.

**Coverage areas**

Job management tests cover:
- Creating one-time and recurring cron jobs
- Validation of cron expressions and required fields
- Listing jobs with status and type filters
- Job detail retrieval and 404 handling
- Cancel and retry operations with validation
- Scheduled jobs not being picked up before their run time

Job execution tests cover:
- End-to-end job execution through the poller
- Failed jobs retried with backoff until max attempts
- Priority ordering
- Cron job rescheduling after completion
- Unknown handler types failing gracefully
- Concurrent processing of multiple jobs
- Stale claim recovery returning jobs to pending
- HttpCallbackHandler with WireMock verification
- Metrics endpoint returning queue and execution statistics

</details>

## Production considerations

<details>
<summary><b>Scaling</b></summary>

The system scales horizontally by running multiple service instances.
Each instance operates independently, claiming and processing jobs through the shared PostgreSQL database.
There is no need for instance coordination.

For high-throughput scenarios, consider:
- Increasing the batch size and concurrency limits
- Running more service instances
- Using PostgreSQL read replicas for metrics queries
- Partitioning the jobs table by date or status

</details>

<details>
<summary><b>Monitoring</b></summary>

In production, integrate the metrics endpoint with your monitoring stack, andcreate proper alerts.
Key metrics to watch:
- Pending job count (growing backlog would indicate capacity issues)
- Failed job count (increasing failures may indicate handler bugs or external service issues)
- Execution time percentiles (degrading performance may indicate resource constraints)
- Claimed job age (old claims may indicate instance health issues)

</details>

<details>
<summary><b>Database maintenance</b></summary>

Over time, completed and failed jobs accumulate in the database.
Implement a cleanup strategy appropriate for your retention requirements:
- Archive old jobs to cold storage
- Delete completed jobs older than a threshold
- Partition the jobs table by date for faster bulk deletes

The job_attempts table grows proportionally with job volume and retry rates.
Include it in your cleanup strategy.

</details>

<details>
<summary><b>Potential enhancements</b></summary>

Several enhancements could improve the system for specific production needs:

**LISTEN/NOTIFY for reduced latency**

PostgreSQL can push notifications to subscribers when jobs are inserted.
This would wake pollers immediately instead of waiting for the next poll cycle.

This wasn't considered because the adaptive polling already achieves sub-second latency under load,
and LISTEN/NOTIFY adds complexity. Each instance needs a dedicated connection for listening,
notifications are lost if no one is subscribed, and you still need polling as a fallback for missed notifications.
The benefit (faster pickup when queue is idle) doesn't justify the added connection management and error handling
in the majority of the cases.

**Per-job timeouts**

A timeout column would allow different handlers to have different execution limits.

This wasn't considered because most job systems work fine with a single global timeout, and
per-job timeouts add schema complexity and requires a runtime validation to check that the timeout
is less than the stale threshold.
If needed, handlers can implement their own internal timeouts for specific operations.

**Job deduplication**

An idempotency key with a unique constraint would prevent duplicate submissions.

This wasn't considered because duplication should be rare with the current implementation, and
would increase the complexity of the project.

**DTOs subproject**

Publishing a separate library containing the API data classes would let consumer services
import it as a dependency, getting compile-time safety and IDE support when calling the job queue.

This is organizational overhead that only pays off when multiple services consume the API.
Considering this is a single service, this as considered as added complexity and avoided for that reason.
If the job queue becomes shared infrastructure, this would be worth adding.

**Structured error codes**

Adding machine-readable error identifiers (string codes like `INVALID_CRON_EXPRESSION` or numeric codes like `4001`)
to API error responses. This lets clients distinguish between different failure reasons within the same HTTP status.

For this exercise scope, HTTP status codes with descriptive messages are sufficient.
Error codes become important when external teams consume the API and need stable identifiers for error handling logic.

**Jakarta validations**

Using `@NotBlank`, `@Valid` annotations on DTOs for automatic validations.

This wasn't done because the current service-layer validation is explicit and testable.
Jakarta validations are simple and more declarative, but could be considered an opinionated addition and 
requires understanding the validation framework.

</details>
