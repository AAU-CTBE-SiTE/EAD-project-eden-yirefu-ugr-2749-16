# EthioWork AI — Phase 7 Verification Checklist (Tasks 7.1–7.8)

This checklist documents what was **statically verified** during Phase 7 packaging and what **must be executed locally** on Windows (Java 21, Maven, Docker Desktop, PostgreSQL 16). Do **not** mark local tests as passed until executed in your environment.

## 1. Before Running Verification

1. **Preserve your locally fixed Gateway test:** Copy your verified `api-gateway/src/test/java/ethiowork/apigateway/GatewaySecurityTest.java` before running `clean verify` (note: `api-gateway/` in this package is byte-identical to Task 7.1/7.2).
2. **Maven Wrapper scripts:** Ensure `mvnw` and `mvnw.cmd` exist in `work-management-service/` (copy from `identity-service/` if missing).
3. **Environment variables:** Add the two new keys from `.env.example` to your local `.env`:
   - `WORK_MANAGEMENT_INTERNAL_URL=http://localhost:8082`
   - `IDENTITY_INTERNAL_SERVICE_KEY=<generate distinct random >= 32 bytes>`
4. **Databases:** Ensure Docker Desktop is running for Testcontainers tests and `postgres-identity` / `postgres-work` containers.

## 2. Full Maven `clean verify` (All 5 Services)

```powershell
foreach ($svc in "config-server", "discovery-server", "identity-service", "work-management-service", "api-gateway") {
    Push-Location $svc
    try {
        .\mvnw.cmd clean verify
        if ($LASTEXITCODE -ne 0) {
            throw "Build failed: $svc"
        }
    }
    finally {
        Pop-Location
    }
}
```

## 3. Manual Smoke / Security Checklist (Through Gateway `http://localhost:8080`)

- [ ] Config Server (`8888`), Discovery Server (`8761`), Identity (`8081`), Work Management (`8082`), and Gateway (`8080`) all report `UP` (`/actuator/health/readiness`).
- [ ] `GET http://localhost:8080/internal/security/token-versions` returns `403`.
- [ ] `POST /api/accounts` rejects `role=EMPLOYEE` (`409`).
- [ ] `POST /api/employees` creates inactive-first employee (`ACTIVE` when Identity up; `IDENTITY_PENDING` on simulated outage, recoverable via `POST /api/employees/{id}/retry` without password if Identity already created it).
- [ ] `POST /api/clients` (`ADMIN` `201`), duplicate name (`409`), `EMPLOYEE` (`403`), `MANAGER` sees only clients of managed projects.
- [ ] `POST /api/projects` rejects non-`MANAGER` / inactive `MANAGER` (`409`); `EMPLOYEE` gets `clientName` only (no `clientId` or `budget`, `FR-CL-05`).
- [ ] `PATCH /api/accounts/{managerId}/status` (`active=false`) or `/role` (`ADMIN`) returns `409` with `blockingProjects` while manager holds `ACTIVE` projects; returns `503` and cancels safely if Work Management is unreachable.
- [ ] `POST /api/projects/{id}/members` adds active `EMPLOYEE` (`201`), rejects duplicate (`409`); `MANAGER` reads assigned employees via `GET /api/employees` and gets `403` for non-members and writes.
- [ ] `POST /api/tasks` returns `403` for `ADMIN` and `EMPLOYEE` (`BR-02`), `201` for assigned `MANAGER`; verifies `TODO -> IN_PROGRESS -> IN_REVIEW -> return (feedback) -> IN_REVIEW -> COMPLETED` (`BR-08`) and blocks shrinking project dates past task deadlines (`BR-19`).
- [ ] `POST /api/timesheets` rejects future dates (`Africa/Addis_Ababa`), non-members, and `hours > 24`; `PATCH /api/projects/{id}/manager` transfers timesheet approval authority to the new manager (`BR-23`).
- [ ] `GET /api/dashboards/admin`, `/manager`, `/employee` enforce strict role exclusivity (`403` cross-role).
- [ ] `X-Trace-Id` header echoes and propagates across Identity and Work Management; `audit_records` rows exist in both databases with no passwords/tokens/keys.
- [ ] Unapproved features remain absent: no `BR-26`–`29`, no `FR-TS-05` edit/resubmit, no `FR-RP-04` weekly report, no `OI-10` deactivation cleanup.

## 4. Known Open Items & Pre-Deployment Actions

- `OI-1`, `OI-7`, `OI-10` remain open for capstone advisor confirmation.
- Credential rotation (including PostgreSQL `ALTER USER ... WITH PASSWORD ...` for both DB volumes) remains deferred until pre-deployment hardening.
- `docs/spec-traceability.md` and original proposal table text for Tasks 7.6–7.8 "Done when" criteria were not present in the workspace bundle.
- `requirements-v0.7-draft`, `use-cases-v1.3-draft`, and `BR-26`–`29` remain unapproved and excluded.
