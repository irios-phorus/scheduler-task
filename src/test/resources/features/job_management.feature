Feature: Job Management
  Users should be able to create, list, inspect, cancel, and retry jobs via the API

  Scenario: Successfully create a one time job
    Given the caller has prepared a job request:
      | type | priority | maxAttempts |
      | log  | 5        | 3           |
    And the payload contains:
      | key     | value            |
      | message | Test job payload |
    When the POST "/api/jobs" endpoint is called
    Then the service returns HTTP 201
    And the response contains a job with type "log"
    And the response contains a job with status "PENDING"

  Scenario: Successfully create a recurring cron job
    Given the caller has prepared a job request:
      | type | priority | maxAttempts | cronExpr    |
      | log  | 0        | 5           | 0 * * * * * |
    And the payload contains:
      | key     | value           |
      | message | Scheduled task  |
    When the POST "/api/jobs" endpoint is called
    Then the service returns HTTP 201
    And the response contains a job with type "log"

  Scenario: Fail to create a job with invalid cron expression
    Given the caller has prepared a job request:
      | type | priority | maxAttempts | cronExpr     |
      | log  | 0        | 5           | not_valid    |
    And the payload contains:
      | key     | value |
      | message | test  |
    When the POST "/api/jobs" endpoint is called
    Then the service returns HTTP 400

  Scenario: List all jobs
    Given a job exists in the system with type "log"
    When the GET "/api/jobs" endpoint is called
    Then the service returns HTTP 200
    And the response contains a list of jobs

  Scenario: List jobs filtered by status
    Given a job exists in the system with type "log"
    When the GET "/api/jobs?status=PENDING" endpoint is called
    Then the service returns HTTP 200
    And all returned jobs have status "PENDING"

  Scenario: List jobs filtered by type
    Given a job exists in the system with type "simulated_work"
    When the GET "/api/jobs?type=simulated_work" endpoint is called
    Then the service returns HTTP 200
    And all returned jobs have type "simulated_work"

  Scenario: Get a specific job by ID
    Given a job exists in the system with type "log"
    When the GET job detail endpoint is called
    Then the service returns HTTP 200
    And the response contains the job detail

  Scenario: Get a nonexistent job returns 404
    When the GET "/api/jobs/00000000-0000-0000-0000-000000000000" endpoint is called
    Then the service returns HTTP 404

  Scenario: Cancel a pending job
    Given a job exists in the system with type "log"
    When the DELETE job endpoint is called
    Then the service returns HTTP 204

  Scenario: Fail to cancel a job that is not pending
    When the DELETE "/api/jobs/00000000-0000-0000-0000-000000000000" endpoint is called
    Then the service returns HTTP 400

  Scenario: Retry a failed job
    Given a job that has failed exists in the system
    When the retry endpoint is called for that job
    Then the service returns HTTP 204

  Scenario: Fail to retry a job that is not failed
    Given a job exists in the system with type "log"
    When the retry endpoint is called for that job
    Then the service returns HTTP 400

  Scenario: Create job with minimal required fields
    Given the caller has prepared a minimal job request with type "log"
    When the POST "/api/jobs" endpoint is called
    Then the service returns HTTP 201
    And the response contains a job with type "log"

  Scenario: Create job with scheduled run time in the future
    Given the caller has prepared a job request:
      | type | priority | maxAttempts |
      | log  | 0        | 3           |
    And the payload contains:
      | key     | value |
      | message | test  |
    And the job is scheduled to run in the future
    When the job is created via API
    Then the job should not be picked up immediately

  Scenario: List jobs with invalid status returns 400
    When the GET "/api/jobs?status=INVALID_STATUS" endpoint is called
    Then the service returns HTTP 400
