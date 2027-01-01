# EthioWork AI — Phase 9 Development Log

**Date:** January 1, 2027
**Phase:** 9 — Secured AI Assistant Microservice
**Branch:** `main`
**Commit:** `172b17c881efdbc8fdf4fe5debba59440c7dcd9b`
**Status:** Implementation, automated tests, and live integration verified. Full phase acceptance review remains pending.

## 1. Objective

Implement a dedicated Spring AI microservice that provides authenticated, role-aware AI assistance using the locally hosted Ollama model and authorized read-only data from the Work Management service.

## 2. Implementation

### AI service foundation
- Created the `ai-service` Spring Boot microservice on port `8083`.
- Integrated Spring AI `2.0.4` with the Ollama model starter.
- Configured `qwen2.5:3b` as the local chat model.
- Added Config Server and Eureka client integration.
- Added health, liveness, and readiness support.
- Added validated JWT and Work Management configuration properties.

### Authentication and authorization
- Configured JWT signature and issuer validation using the shared HS256 secret.
- Required authentication for AI chat endpoints.
- Used the original caller bearer token when validating the caller with Work Management.
- Compared the JWT subject and role with the live caller context returned by Work Management.
- Stopped processing when live caller validation fails.
- Passed server-derived caller context to the AI tool through Spring AI `ToolContext`.
- Did not expose the bearer token as model input.

### Work Management integration
- Added a Work Management client for `/api/work-management/me`.
- Added a dashboard client that selects a fixed dashboard endpoint according to the validated caller role.
- Added the `getMyDashboard` read-only AI tool.
- Forwarded the original bearer token to Work Management so its own security rules remain authoritative.
- Restricted the initial AI tool to dashboard retrieval; no write tools or model-controlled arbitrary URLs were introduced.

### Chat endpoint
- Added `POST /api/ai/chat`.
- Added request validation with a maximum message length of 4,000 characters.
- Added the AI chat service and response DTO.
- Integrated the chat service with the configured Ollama model.

### Gateway and configuration
- Added the Gateway route `Path=/api/ai/**` to `lb://ai-service`.
- Increased the Gateway HTTP client read timeout to `120s` to accommodate local model response times.
- Added `ai-service-dev.yml` to the Config Server native configuration directory.
- Verified Config Server delivery of the AI service development configuration.

## 3. Automated verification

### AI service
Command:

`.\identity-service\mvnw.cmd -f .\ai-service\pom.xml clean verify`

Result:
- 20 tests run.
- 0 failures.
- 0 errors.
- 0 skipped.
- `BUILD SUCCESS`.

Test coverage includes:
- Work Management caller lookup.
- Role-specific dashboard endpoint selection.
- Caller identity and role consistency checks.
- AI tool context and authorization behavior.
- AI chat security behavior.

### API Gateway
Command:

`.\identity-service\mvnw.cmd -f .\api-gateway\pom.xml clean verify`

Result:
- 5 tests run.
- 0 failures.
- 0 errors.
- 0 skipped.
- `BUILD SUCCESS`.

The Spring Cloud LoadBalancer default-cache warning appeared during testing. It did not cause a test or build failure. Caffeine caching remains a production optimization to consider.

## 4. Live integration verification

The following checks were performed on January 1, 2027:

| Component or integration | Observed result |
|---|---|
| Identity Service health | UP |
| Work Management health | UP |
| Config Server health | UP |
| Eureka health | UP |
| AI Service health | UP |
| AI Service Eureka registration | HTTP 200 / registered UP |
| Ollama API | Responding |
| Local model | `qwen2.5:3b` available |
| AI configuration delivery | Verified |
| Work Management caller lookup | Successful |
| Direct authenticated AI request | Successful |
| Gateway authenticated AI request | Successful |

The authenticated AI request returned dashboard information through the AI service. The test database had no populated business records, so the returned dashboard counts were zero.

The direct AI request completed in approximately 41.59 seconds. The successful Gateway request completed in approximately 35.88 seconds after the Gateway read timeout was increased.

## 5. Security design boundaries

The AI service validates JWT signature, issuer, and expiry. It also performs live caller validation through Work Management before processing a chat request.

The AI service does not independently query the Identity database or maintain its own account-revocation database. Live account and token revocation validation remains the responsibility of the existing Work Management security integration.

Work Management remains responsible for enforcing the actual permissions associated with the authenticated caller.

The initial tool capability is read-only dashboard retrieval. This phase does not introduce arbitrary API access, model-controlled user IDs, or write operations.

## 6. Git evidence

Implementation commit:

`172b17c feat: add secured AI assistant microservice`

Push confirmation:

`6522221..172b17c main -> main`

The local `HEAD` and `origin/main` hashes were verified to match:

`172b17c881efdbc8fdf4fe5debba59440c7dcd9b`

The implementation commit contains 26 files, with 1,253 insertions and 1 deletion.

Five existing backup/audit files were intentionally left untracked and were not included in the commit.

## 7. Remaining acceptance review

The successful implementation and tests above do not automatically establish that every Phase 9 requirement is complete.

Before marking Phase 9 fully complete, review the official project requirements and confirm any remaining requirements for:
- Additional role-specific AI behavior and dashboard scenarios.
- Negative authorization and failure-path integration tests.
- AI response quality and correctness using representative populated business data.
- Operational configuration and production-readiness requirements.
- Documentation and live-defense evidence.

Do not treat this list as proof that any unimplemented requirement has passed.

## 8. Conclusion

The dedicated AI microservice, Spring AI/Ollama integration, authenticated caller validation, read-only dashboard tool, Gateway routing, and Config Server configuration were implemented and verified through automated tests and live integration requests.

The implementation was committed and pushed to the project's `main` branch as `172b17c`.

Full Phase 9 completion remains subject to the official acceptance-criteria review.
