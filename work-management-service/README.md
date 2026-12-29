# work-management-service

Work Management Service for EthioWork AI (Phase 7, Task 7.1 foundation).

## Responsibilities (Task 7.1)
- Runs on port `8082` with its own isolated PostgreSQL 16 database (`ethiowork_work`, host port `5433` in local dev).
- Registers with Eureka Discovery Server and imports optional Config Server configuration.
- Validates HS256 JWT tokens independently (signature, expiration, and issuer `iss`).
- Synchronizes token-version snapshots from `identity-service` (`GET /internal/security/token-versions`) using its dedicated `WORK_MANAGEMENT_INTERNAL_SERVICE_KEY` and `X-Service-Id: work-management-service`.
- Fails closed (`503`) before initial sync succeeds or when the monotonic snapshot age reaches `25s`, and exposes `revocationSync` in Spring Boot 4 `/actuator/health/readiness`.
- Provides `GET /api/work-management/me` as a protected Task 7.1 verification endpoint.

No domain or audit tables are created yet (deferred to Tasks 7.2+ and the dedicated audit task).

## Maven Wrapper note
Copy `mvnw` and `mvnw.cmd` from `identity-service/` into this directory before running `.\mvnw.cmd clean verify`. `.mvn/wrapper/maven-wrapper.properties` is already configured to match the repository (`3.3.4` / Apache Maven `3.10.2`).
