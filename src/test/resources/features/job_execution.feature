Feature: Job Execution
  The system should process jobs, handle retries, and manage job lifecycle

  Scenario: Job is picked up and executed successfully
    Given a job exists in the system with type "log"
    And the payload contains:
      | key     | value                     |
      | message | Integration test message  |
    When the job is created via API
    And the system processes jobs for 3 seconds
    Then the job status should be "COMPLETED"
    And the job should have 1 attempt recorded

  Scenario: Failed job is retried with backoff
    Given the caller has prepared a job request:
      | type            | priority | maxAttempts |
      | simulated_work  | 0        | 3           |
    And the payload contains:
      | key        | value |
      | durationMs | 10    |
      | shouldFail | true  |
    When the job is created via API
    And the system processes jobs for 8 seconds
    Then the job status should be "FAILED"
    And the job should have multiple attempts recorded

  Scenario: Priority ordering is respected
    Given a low priority job is created with priority 1
    And a high priority job is created with priority 10
    When the system processes jobs for 3 seconds
    Then the high priority job should be completed first

  Scenario: Metrics endpoint returns queue statistics
    Given a job exists in the system with type "log"
    When the GET "/api/metrics" endpoint is called
    Then the service returns HTTP 200
    And the response contains queue metrics

  Scenario: Cron job is rescheduled after completion
    Given a cron job is created with expression "* * * * * *"
    When the system processes jobs for 3 seconds
    Then the cron job should be rescheduled with a new run time

  Scenario: Job with unknown handler type fails gracefully
    Given the caller has prepared a job request:
      | type          | priority | maxAttempts |
      | unknown_type  | 0        | 1           |
    And the payload contains:
      | key  | value |
      | data | test  |
    When the job is created via API
    And the system processes jobs for 3 seconds
    Then the job status should be "FAILED"

  Scenario: Multiple jobs are processed concurrently
    Given 5 jobs are created with type "simulated_work" and duration 100ms
    When the system processes jobs for 3 seconds
    Then all jobs should be completed

  Scenario: Job execution time is recorded in metrics
    Given a job exists in the system with type "log"
    And the payload contains:
      | key     | value      |
      | message | Timing job |
    When the job is created via API
    And the system processes jobs for 3 seconds
    When the GET "/api/metrics" endpoint is called
    Then the service returns HTTP 200
    And the metrics should contain execution time statistics

  Scenario: Stale claimed job is recovered
    Given a job is created and manually marked as stale claimed
    When the system waits for stale recovery to run
    Then the stale job should be returned to pending status

  Scenario: HttpCallbackHandler executes successfully
    Given the caller has prepared a job request:
      | type          | priority | maxAttempts |
      | http_callback | 0        | 3           |
    And the payload contains an HTTP callback configuration
    When the job is created via API
    And the system processes jobs for 3 seconds
    Then the job status should be "COMPLETED"
    And the callback endpoint should have been called with the correct body

  Scenario: HttpCallbackHandler fails on missing callbackUrl
    Given the caller has prepared a job request:
      | type          | priority | maxAttempts |
      | http_callback | 0        | 1           |
    And the payload contains:
      | key  | value |
      | data | test  |
    When the job is created via API
    And the system processes jobs for 3 seconds
    Then the job status should be "FAILED"
