# EthioWork AI — Spring Cloud Infrastructure & Identity Service

**AI-Powered Outsourcing and Workforce Management Platform**

Capstone project for Addis Ababa University — Enterprise Application Development (EAD).

This repository contains the initial Spring Cloud microservices infrastructure and the Identity Service, including its dedicated PostgreSQL database.

## 1. Current Project Scope

The current milestone establishes the microservices infrastructure and Identity Service foundation.

| Component | Port | Responsibility |
|---|---:|---|
| Config Server | 8888 | Centralized external configuration |
| Discovery Server | 8761 | Netflix Eureka service registry |
| API Gateway | 8080 | Application entry point and service routing |
| Identity Service | 8081 | Authentication and account management |
| PostgreSQL | 5432 | Dedicated Identity Service database |

The Identity Service currently supports:

- Three account roles: ADMIN, MANAGER, and EMPLOYEE.
- Account creation and management by ADMIN users.
- Stateless JWT authentication.
- BCrypt password hashing.
- Account activation and deactivation.
- Role-based endpoint authorization.
- Account pagination and filtering.
- Rejection of authentication attempts from inactive accounts.
- JWT invalidation when an account's security state or role changes.
- Protection against removing or demoting the last active administrator.
- Database migrations managed by Flyway.

**Not included in this milestone:** Work Management, AI/Ollama, and frontend applications. These are planned development stages.

## 2. Technology Stack

| Component | Version / Technology |
|---|---|
| Java | 21 |
| Spring Boot | 4.1.4 |
| Spring Cloud | 2025.1.6 |
| Maven Wrapper | 3.3.4 |
| Locally verified Maven distribution | Apache Maven 3.10.2 |
| Database | PostgreSQL 16 |
| Database migration | Flyway |
| Persistence | Spring Data JPA / Hibernate |
| Security | Spring Security |
| Authentication | OAuth2 Resource Server JWT (HS256) |
| Password hashing | BCrypt |

Spring Boot 4 modular starters used by the Identity Service include:

- `spring-boot-starter-webmvc`
- `spring-boot-starter-data-jpa`
- `spring-boot-starter-validation`
- `spring-boot-starter-security`
- `spring-boot-starter-security-oauth2-resource-server`
- `spring-boot-starter-flyway`
- `spring-boot-starter-webmvc-test`

## 3. Project Structure

```text
EthioWork-AI/
├── api-gateway/
│   ├── pom.xml
│   ├── mvnw
│   ├── mvnw.cmd
│   └── src/
├── config-server/
│   ├── local-config/
│   ├── pom.xml
│   ├── mvnw
│   ├── mvnw.cmd
│   └── src/
├── discovery-server/
│   ├── pom.xml
│   ├── mvnw
│   ├── mvnw.cmd
│   └── src/
├── identity-service/
│   ├── pom.xml
│   ├── mvnw
│   ├── mvnw.cmd
│   └── src/
│       ├── main/
│       │   ├── java/ethiowork/identityservice/
│       │   └── resources/
│       │       └── db/migration/
│       └── test/
├── .github/
│   └── workflows/
│       └── ci.yml
├── docs/
├── scripts/
│   └── load-env.ps1
├── docker-compose.yml
├── .env.example
├── .gitignore
└── README.md
```

Project requirements, business rules, use cases, and development records are maintained in the `docs/` directory of the main GitHub repository.

## 4. Infrastructure Status

### Discovery Server

- Eureka Discovery Server configured.
- Service registration verified locally.
- Runs on port `8761`.

### Config Server

- Spring Cloud Config Server configured on port `8888`.
- Native configuration backend is the verified default for local development.
- Loads local configuration from `config-server/local-config/`.
- A separate Git-backed profile is configured for the private GitHub configuration repository.
- Local Config Server startup and configuration retrieval have been verified.

**Pending:** GitHub organization approval for private configuration repository access. Git-backed configuration retrieval has not yet been verified.

### API Gateway

- Spring Cloud Gateway Server WebMVC.
- Eureka-based service discovery.
- Runs on port `8080`.
- Identity routes are configured for authentication and account management.

### Identity Service

- Runs on port `8081`.
- Connects to its dedicated PostgreSQL database.
- Uses Flyway for database schema migrations.
- Registers with Eureka.
- Uses stateless JWT authentication with database-backed token-version validation.
- Invalidates previously issued tokens after account role or security-state changes.
- Protects the last active administrator from deactivation or demotion.

## 5. Database

The Identity Service uses a dedicated PostgreSQL 16 database:

| Setting | Value |
|---|---|
| Database | `ethiowork_identity` |
| Database user | `ethiowork_identity_user` |
| Container | `ethiowork-postgres-identity` |
| Host port | `5432` |

Flyway applies versioned database migrations from:

- `V1`: Creates the users table.
- `V2`: Adds the `token_version` column for JWT invalidation.
- `V3`: Creates the administrator-invariant lock table used to serialize last-active-administrator checks.

Migration files are located in:

```text
identity-service/src/main/resources/db/migration/
```

Hibernate uses:

```yaml
spring:
  jpa:
    hibernate:
      ddl-auto: validate
```

This keeps Flyway responsible for schema changes and Hibernate responsible for validating the mapped schema.

## 6. Environment Configuration

Copy `.env.example` to `.env`:

```powershell
Copy-Item .\.env.example .\.env
```

Configure the local values in `.env`.

Important variables:

| Variable | Purpose |
|---|---|
| `CONFIG_REPO_URI` | Private configuration repository URL |
| `CONFIG_REPO_BRANCH` | Configuration repository branch |
| `GIT_USERNAME` | GitHub username for private configuration access |
| `GIT_TOKEN` | GitHub access token |
| `CONFIG_SERVER_URL` | Config Server URL |
| `EUREKA_URL` | Eureka registration URL |
| `IDENTITY_DB_NAME` | PostgreSQL database name |
| `IDENTITY_DB_USER` | PostgreSQL username |
| `IDENTITY_DB_PASSWORD` | Local PostgreSQL password |
| `IDENTITY_DB_URL` | JDBC database URL |
| `JWT_SECRET` | HS256 signing secret, at least 32 characters |
| `JWT_ISSUER` | JWT issuer |
| `JWT_EXPIRATION_SECONDS` | JWT expiration in seconds |
| `ADMIN_BOOTSTRAP_ENABLED` | Enables initial administrator creation |
| `ADMIN_BOOTSTRAP_FULL_NAME` | Initial administrator name |
| `ADMIN_BOOTSTRAP_EMAIL` | Initial administrator email |
| `ADMIN_BOOTSTRAP_PASSWORD` | Initial administrator password |

**Security rules:**

- Never commit `.env`.
- Never commit access tokens or passwords.
- Commit `.env.example` with placeholder values only.
- Do not place secrets in Java source files, configuration files, or Docker images.

The `.env` file is not automatically loaded by PowerShell or Spring Boot. This project provides a reusable environment loader.

From the project root, dot-source the script in every new PowerShell terminal before starting a service that needs environment variables:

```powershell
. .\scripts\load-env.ps1
```
Docker Compose reads the project-root `.env` file automatically.

Do not share environment values or paste secrets into logs or screenshots.

## 7. PostgreSQL Setup

Start the database:

```powershell
docker compose up -d postgres-identity
```

Check its status:

```powershell
docker compose ps
```

The database must be healthy before starting the Identity Service.

## 8. Starting the Applications

Start the applications in this order.

### 1. Discovery Server

```powershell
Set-Location .\discovery-server
.\mvnw.cmd spring-boot:run
```

### 2. Config Server

```powershell
Set-Location .\config-server
.\mvnw.cmd spring-boot:run
```

### 3. Identity Service

Load the environment variables from the project root first, then:

```powershell
Set-Location .\identity-service
.\mvnw.cmd spring-boot:run
```

### 4. API Gateway

```powershell
Set-Location .\api-gateway
.\mvnw.cmd spring-boot:run
```

Each application should be started in its own terminal window.

## 9. Authentication API

The following endpoints are currently implemented.

| Method | Endpoint | Access |
|---|---|---|
| POST | `/api/auth/login` | Public |
| GET | `/api/auth/me` | Authenticated |
| POST | `/api/accounts` | ADMIN |
| GET | `/api/accounts` | ADMIN |
| PATCH | `/api/accounts/{id}/status` | ADMIN |

The API Gateway is the intended entry point.

### Login

```powershell
$login = Invoke-RestMethod -Method Post `
    -Uri "http://localhost:8080/api/auth/login" `
    -ContentType "application/json" `
    -Body '{"email":"YOUR_ADMIN_EMAIL","password":"YOUR_ADMIN_PASSWORD"}'

$token = $login.accessToken
```

### Get Current Account

```powershell
Invoke-RestMethod `
    -Uri "http://localhost:8080/api/auth/me" `
    -Headers @{ Authorization = "Bearer $token" }
```

### Create an Employee Account

ADMIN authorization is required.

```powershell
Invoke-RestMethod -Method Post `
    -Uri "http://localhost:8080/api/accounts" `
    -Headers @{ Authorization = "Bearer $token" } `
    -ContentType "application/json" `
    -Body '{"fullName":"Employee Name","email":"employee@example.com","password":"CHANGE_THIS_PASSWORD","role":"EMPLOYEE"}'
```

### List and Filter Accounts

```powershell
Invoke-RestMethod `
    -Uri "http://localhost:8080/api/accounts?role=EMPLOYEE&active=true&page=0&size=20" `
    -Headers @{ Authorization = "Bearer $token" } |
    ConvertTo-Json -Depth 5
```

## 10. Testing and Verification

The Identity Service has been locally compiled, tested, and started against PostgreSQL.

| Verification | Result |
|---|---|
| Identity Service compilation | Passed |
| Identity Service unit tests | Passed |
| Identity Service integration tests | Passed |
| Total Identity Service tests | 18 passed |
| H2 test database migration | Passed |
| PostgreSQL connection | Verified |
| PostgreSQL Flyway migration | Verified |
| Identity Service startup | Verified |
| Eureka registration | Verified |
| Config Server private Git repository access | Pending approval |

The three infrastructure applications have also previously passed their individual Maven build and startup checks.

Run the verification command for each application from the project root:

```powershell
foreach ($svc in "config-server", "discovery-server", "api-gateway", "identity-service") {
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

A successful build of all four applications is required before treating the complete repository build as verified.

## 11. Separate Configuration Repository

Centralized configuration is maintained in a separate GitHub repository:

`EAD-project-eden-yirefu-ugr-2749-16-config`

It contains externalized configuration files, for example:

```text
application.yml
api-gateway.yml
api-gateway-docker.yml
```

The configuration repository is separate from the main application repository. Application source code belongs in the main repository, not the configuration repository.

## 12. Development Roadmap

- [x] Initial project foundation and requirements
- [x] Spring Cloud infrastructure
- [x] Identity Service foundation
- [x] JWT authentication
- [x] Role-based account authorization
- [x] PostgreSQL integration and Flyway migrations
- [ ] Client Management Service
- [ ] Project Management Service
- [ ] Task Management Service
- [ ] Timesheet Management Service
- [ ] Spring AI service and authorized AI tools
- [ ] React frontend
- [ ] Distributed tracing and observability
- [ ] Complete Docker deployment
- [ ] GitHub Actions CI/CD pipeline
- [ ] Final integration and demonstration

## 13. Repository Structure and Development Practices

The main repository contains the application source code, tests, infrastructure, and project documentation.

The separate configuration repository contains externalized service configuration.

Development follows incremental implementation and verification. Each service should be tested independently and then integrated with the other services.

**Project:** EthioWork AI
**Institution:** Addis Ababa University
**Course:** Enterprise Application Development
**Status:** Active development
