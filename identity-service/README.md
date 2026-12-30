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
