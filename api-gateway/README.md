# api-gateway

Single public entry point for EthioWork AI (`8080`) using Spring Cloud Gateway Server WebMVC.

## Responsibilities (Task 7.1)
- Routes `identity-service` (`/api/auth/**`, `/api/accounts/**`) and `work-management-service` (`/api/work-management/**`, `/api/employees/**`, `/api/clients/**`, `/api/projects/**`, `/api/tasks/**`, `/api/timesheets/**`, `/api/dashboards/**`, `/api/reports/**`) in the shared base YAML for both `dev` and `docker` profiles.
- Validates HS256 JWT signatures, expiration, and issuer (`iss`).
- Synchronizes token-version snapshots from `identity-service` every `10s` (3s timeout) using `GATEWAY_INTERNAL_SERVICE_KEY` and `X-Service-Id: api-gateway`.
- Fails closed (`503`) before initial sync succeeds or once monotonic snapshot age reaches `25s`, reporting `revocationSync` in `/actuator/health/readiness`.
- Blocks `/internal/**` explicitly (`denyAll()`). The legacy `/internal/config-health` route has been removed.
- Enforces CORS using `CORS_ALLOWED_ORIGINS` (wildcards rejected at startup).
