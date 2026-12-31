# EthioWork AI — Phase 7 Complete (Tasks 7.1–7.8)

Microservices platform for **EthioWork AI** (AAU EAD capstone project), implemented on the approved **`requirements-v0.6`** and **`BR-01`–`BR-25`** baseline.

> **Excluded / Unapproved (intentionally NOT implemented):** `BR-26`–`BR-29`, `FR-PR-10`, `FR-TS-05` (editing/resubmitting rejected timesheets), `FR-RP-04` (weekly summary report), `OI-10` employee-deactivation task/membership cleanup.

## 1. Services & Ports

| Service | Port | Responsibility |
|---|---:|---|
| Config Server | 8888 | Centralized external configuration (native local default; optional Git profile) |
| Discovery Server | 8761 | Netflix Eureka service registry |
| API Gateway | 8080 | Single public entry point, routing, CORS, HS256 JWT + issuer validation, revocation fail-closed |
| Identity Service | 8081 | Auth, BCrypt, JWT issuance, accounts (`BR-18`), recoverable manager-change workflow (`FR-AU-09`–`11`), internal token/employee/manager APIs, audit records (`V5`, `V6`) |
| Work Management Service | 8082 | Employees (7.2), Clients (7.3), Projects & reservations (7.4), Project Members & MANAGER scoping (7.5), Tasks state machine (7.6), Timesheets & `Africa/Addis_Ababa` clock rules (7.7), Dashboards (7.8), audit records (`V1`–`V7`) |
| PostgreSQL (Identity) | 5432 | Dedicated database `ethiowork_identity` |
| PostgreSQL (Work Management) | 5433 | Dedicated database `ethiowork_work` |

## 2. Technology Stack

- Java 21, Spring Boot `4.1.4`, Spring Cloud `2025.1.6`, Maven Wrapper `3.3.4` (`Apache Maven 3.10.2`)
- PostgreSQL 16 (two isolated Docker Compose containers), Flyway (`V1`–`V6` in Identity; `V1`–`V7` in Work Management)
- Spring Security 7, OAuth2 Resource Server (HS256 JWT with issuer validation), BCrypt
- End-to-end `X-Trace-Id` correlation and append-only `audit_records` written atomically in business transactions
- Injectable `Clock` (`Africa/Addis_Ababa`) for deterministic overdue & timesheet future-date checks (`NFR-TST-02`)

## 3. Environment Configuration

Copy `.env.example` to `.env` (never commit `.env`) and provide **four distinct** cryptographically strong random values (>= 32 bytes each):

- `JWT_SECRET`
- `GATEWAY_INTERNAL_SERVICE_KEY` (`api-gateway` -> `identity-service`: `SERVICE_TOKEN_VERSION_READ`)
- `WORK_MANAGEMENT_INTERNAL_SERVICE_KEY` (`work-management-service` -> `identity-service`: `SERVICE_TOKEN_VERSION_READ`, `SERVICE_EMPLOYEE_ACCOUNT_MANAGE`, `SERVICE_MANAGER_ACCOUNT_READ`)
- `IDENTITY_INTERNAL_SERVICE_KEY` (`identity-service` -> `work-management-service`: `SERVICE_MANAGER_CHANGE_MANAGE`)

> **Credential rotation note:** Deferred until final pre-deployment security hardening. Changing DB passwords in `.env` does **not** automatically change passwords inside existing PostgreSQL volumes; run `ALTER USER ... WITH PASSWORD ...` explicitly inside PostgreSQL when rotating.

Load environment variables in PowerShell before starting services:

```powershell
. .\scripts\load-env.ps1
```

## 4. API Summary (Through API Gateway `http://localhost:8080`)

| Area | Endpoints | Access |
|---|---|---|
| Auth | `POST /api/auth/login`, `GET /api/auth/me` | Public login; Authenticated `/me` |
| Accounts | `POST/GET/GET {id}/PATCH {id}/status/PATCH {id}/role /api/accounts` | `ADMIN` (`BR-18` + `FR-AU-09`–`11` active-project check) |
| Employees (7.2, 7.5) | `GET /api/employees/me`, `GET /api/employees[/{id}]`, `POST/PATCH/retry /api/employees` | `EMPLOYEE` (`/me`), `ADMIN` all, `MANAGER` scoped read of managed project members |
| Clients (7.3) | `POST/PATCH /api/clients`, `GET /api/clients[/{id}]` | `ADMIN` write/all, `MANAGER` scoped read, `EMPLOYEE` `403` |
| Projects (7.4) | `POST/GET /api/projects`, `GET/PATCH dates/PATCH manager/PATCH complete/PATCH reopen/GET dashboard` | `ADMIN`, assigned `MANAGER`, joined `EMPLOYEE` (`clientName`-only `FR-CL-05`) |
| Members (7.5) | `POST/GET/DELETE /api/projects/{projectId}/members[/{employeeId}]` | `ADMIN` or assigned `MANAGER`; member `EMPLOYEE` read |
| Tasks (7.6) | `POST /api/tasks`, `GET /api/tasks[/me][/{id}]`, `PATCH {id}/status`, `POST {id}/approve`, `POST {id}/return` | `BR-02`: assigned `MANAGER` create/review (`ADMIN` `403`), assigned `EMPLOYEE` `TODO->IN_PROGRESS->IN_REVIEW` |
| Timesheets (7.7) | `POST /api/timesheets`, `GET /api/timesheets[/me][/{id}]`, `POST {id}/approve`, `POST {id}/reject` | `EMPLOYEE` submit, `ADMIN` or current project `MANAGER` review (`BR-23`, no self-approval) |
| Dashboards (7.8) | `GET /api/dashboards/admin`, `/manager`, `/employee` | Role-exclusive (`FR-RP-01`–`03`) |
| Internal | `/internal/**` | Blocked at public Gateway (`403`); direct service-to-service with dedicated `X-Service-Key` |

## 5. Comprehensive Verification

See **`docs/PHASE-7-VERIFICATION-CHECKLIST.md`** for the complete Windows PowerShell verification sequence (Phase 1 through Phase 7.8), Maven wrapper note, `GatewaySecurityTest.java` preservation note, and acceptance criteria matrix.

## 6. CI (`NFR-DEL-04`)

`.github/workflows/ci.yml` runs on `push` and `pull_request` targeting `main`, executing `./mvnw --batch-mode --no-transfer-progress clean verify` across all five services on `ubuntu-latest` with Java 21.
