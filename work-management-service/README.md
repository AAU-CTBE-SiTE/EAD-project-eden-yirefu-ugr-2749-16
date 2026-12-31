# work-management-service

Work Management Service for EthioWork AI (Phase 7, Task 7.1 foundation).

## Responsibilities (Task 7.1)
- Runs on port `8082` with its own isolated PostgreSQL 16 database (`ethiowork_work`, host port `5433` in local dev).
- Registers with Eureka Discovery Server and imports optional Config Server configuration.
- Validates HS256 JWT tokens independently (signature, expiration, and issuer `iss`).
- Synchronizes token-version snapshots from `identity-service` (`GET /internal/security/token-versions`) using its dedicated `WORK_MANAGEMENT_INTERNAL_SERVICE_KEY` and `X-Service-Id: work-management-service`.
- Fails closed (`503`) before initial sync succeeds or when the monotonic snapshot age reaches `25s`, and exposes `revocationSync` in Spring Boot 4 `/actuator/health/readiness`.
- Provides `GET /api/work-management/me` as a protected Task 7.1 verification endpoint.

Task 7.2 adds `V1__create_employees_table.sql` (no password column). Audit table (`V1__create_audit_records_table.sql`) remains deferred.

## Maven Wrapper note
Copy `mvnw` and `mvnw.cmd` from `identity-service/` into this directory before running `.\mvnw.cmd clean verify`. `.mvn/wrapper/maven-wrapper.properties` is already configured to match the repository (`3.3.4` / Apache Maven `3.10.2`).

## Phase 7 — Task 7.2: Employees (`FR-EM-01`–`06`, `BR-16`, `BR-17`)
- Endpoints:
  - `POST /api/employees` (`ADMIN`) — recoverable inactive-first provisioning via `IdentityAccountClient` (uses `JdkClientHttpRequestFactory` for native HTTP `PATCH` support)
  - `GET /api/employees` (`ADMIN`) — parameterized search (`search` across `fullName`, `email`, `position` with LIKE wildcard escaping), `active` and `provisioningStatus` filters, pagination, and sort-field allowlist
  - `GET /api/employees/me` (`EMPLOYEE`) — own profile (`ADMIN` and `MANAGER` receive `403`)
  - `GET /api/employees/{id}` (`ADMIN`)
  - `PATCH /api/employees/{id}` (`ADMIN`) — updates profile; sets `nameSyncPending = true` if full name sync fails transiently
  - `PATCH /api/employees/{id}/status` (`ADMIN`) — blocks activating incomplete employees (`409`); syncs deactivation/reactivation with Identity
  - `POST /api/employees/{id}/retry` (`ADMIN`) — recovers pending provisioning, dropped create responses (passwordless via `by-request`), status sync, and name sync
- `MANAGER` access to `/api/employees/**` returns `403 Forbidden` until Task 7.5 introduces project membership.
- Short `@Transactional` blocks with `PESSIMISTIC_WRITE` row locks in `EmployeeStateService`; no database transaction is held open during outbound HTTP calls.
- Static `@Test` count: `18` (including `EmployeeWorkflowIntegrationTest` with JDK `HttpServer` stub, `GlobalExceptionHandlerTest`, and Testcontainers `PostgresEmployeeIntegrationTest`).

## Phase 7 Complete Updates (Tasks 7.3–7.8)

- Added Flyway migrations `V2__create_audit_records_table.sql` through `V7__create_timesheets_table.sql` (`V1` untouched; PG16 + H2 `MODE=PostgreSQL` compatible).
- Added `ClockConfig` (`Africa/Addis_Ababa` injectable `Clock`), `TraceIdFilter`, `InternalServiceKeyFilter` (`SERVICE_MANAGER_CHANGE_MANAGE` exclusive to `identity-service`), and atomic `AuditService` (`Propagation.MANDATORY`).
- Implemented Task 7.3 Clients (`/api/clients`), Task 7.4 Projects & internal manager-change reservations (`/api/projects`, `/internal/managers/**`), Task 7.5 Project Members & `MANAGER` employee read scoping (`/api/projects/{id}/members`, scoped `GET /api/employees`), Task 7.6 Tasks state machine (`/api/tasks`), Task 7.7 Timesheets & clock rules (`/api/timesheets`), and Task 7.8 role-scoped Dashboards (`/api/dashboards/{admin,manager,employee}`).
- Extended `GlobalExceptionHandler` for `uk_clients_name`, `uk_project_members_project_employee`, `uk_employees_email` (both PG16 & H2 `violation:` format), `403`, `404`, and `409` problem details.
