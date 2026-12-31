# identity-service

Authentication, HS256 JWT issuance, account management, and internal token-version snapshots (`8081`).

## Key Features (Phase 6 + Task 7.1 Fixes)
- BCrypt password hashing and generic login error responses (`FR-AU-02`, `FR-AU-08`).
- HS256 JWT issuance and validation including issuer (`iss`) verification.
- Flyway migrations `V1` (`users`), `V2` (`token_version`), and `V3` (`admin_invariant_lock`) — unchanged.
- `BR-18` enforced in `AccountService.updateAccountRole`: only `ADMIN` <-> `MANAGER` transitions are allowed.
- `BR-22` concurrent last-active-`ADMIN` protection via `admin_invariant_lock` (`FOR UPDATE`).
- Exact `uk_users_email` constraint translation to HTTP `409`; unrelated integrity errors return `500`.
- Actuator probes `/actuator/health/liveness` and `/actuator/health/readiness` enabled and permitted.
- Internal endpoint `GET /internal/security/token-versions` runs in `REPEATABLE_READ` read-only transaction, validates dedicated per-consumer credentials (`GATEWAY_INTERNAL_SERVICE_KEY` for `api-gateway`, `WORK_MANAGEMENT_INTERNAL_SERVICE_KEY` for `work-management-service`), and rejects Bearer JWTs.

## Phase 7 — Task 7.2 Updates
- Added Flyway migration `V4__add_employee_provisioning_columns.sql` (`provisioning_request_id`, `provisioning_state` defaulting to `READY`; `V1`–`V3` unchanged).
- Public `POST /api/accounts` rejects `role = EMPLOYEE` (`409 Conflict`).
- Public `PATCH /api/accounts/{id}/status` and internal employee status endpoints lock the row (`PESSIMISTIC_WRITE`) and reject activating `PENDING_PROFILE` accounts (`409 Conflict`).
- Least-privilege internal authorities: `api-gateway` receives `SERVICE_TOKEN_VERSION_READ` only; `work-management-service` receives `SERVICE_TOKEN_VERSION_READ` and `SERVICE_EMPLOYEE_ACCOUNT_MANAGE`.
- Internal employee provisioning endpoints (all require `SERVICE_EMPLOYEE_ACCOUNT_MANAGE`):
  - `POST /internal/accounts/employees` (idempotent by `provisioningRequestId`, creates inactive `PENDING_PROFILE` `EMPLOYEE`)
  - `GET /internal/accounts/employees/by-request/{requestId}`
  - `PATCH /internal/accounts/employees/{userId}/complete-provisioning`
  - `PATCH /internal/accounts/employees/{userId}/status`
  - `PATCH /internal/accounts/employees/{userId}/details`
- Static `@Test` count: `53`.

## Phase 7 Complete Updates (Tasks 7.3–7.8)

- Added Flyway migrations `V5__create_audit_records_table.sql` and `V6__create_manager_change_requests_table.sql` (`V1`–`V4` untouched).
- Added `TraceIdFilter` (MDC `traceId` + sanitized `X-Trace-Id` header) registered via `FilterRegistrationBean` at highest precedence.
- Added append-only `AuditService` (`Propagation.MANDATORY`) so business changes and audit records commit atomically in the same DB transaction.
- Added recoverable `FR-AU-09`/`10`/`11` manager-change workflow (`WorkManagementManagerClient` + `ManagerChangeRequest` + `ManagerChangeBlockedException` `409` + `WorkManagementUnavailableException` `503`) running outbound HTTP calls outside DB transactions.
- Added least-privilege `GET /internal/accounts/managers/{managerId}` requiring `SERVICE_MANAGER_ACCOUNT_READ` (granted exclusively to `work-management-service`).
- Added structured `SECURITY_EVENT` logs (zero passwords/tokens/service keys/emails leaked).
