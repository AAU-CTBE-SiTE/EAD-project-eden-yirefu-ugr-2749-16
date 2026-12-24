# identity-service

## Folder Structure

```text
identity-service/
 ├── pom.xml
 ├── README.md
 └── src/
     ├── main/
     │   ├── java/
     │   │   └── ethiowork/
     │   │       └── identityservice/
     │   │           ├── IdentityServiceApplication.java
     │   │           ├── bootstrap/
     │   │           │   └── AdminBootstrapRunner.java
     │   │           ├── config/
     │   │           │   ├── JwtProperties.java
     │   │           │   └── SecurityConfig.java
     │   │           ├── controller/
     │   │           │   ├── AccountController.java
     │   │           │   └── AuthController.java
     │   │           ├── dto/
     │   │           │   ├── AccountResponse.java
     │   │           │   ├── CreateAccountRequest.java
     │   │           │   ├── LoginRequest.java
     │   │           │   ├── LoginResponse.java
     │   │           │   └── UpdateAccountStatusRequest.java
     │   │           ├── entity/
     │   │           │   ├── Role.java
     │   │           │   └── UserAccount.java
     │   │           ├── exception/
     │   │           │   ├── AccountNotFoundException.java
     │   │           │   ├── DuplicateEmailException.java
     │   │           │   ├── GlobalExceptionHandler.java
     │   │           │   └── InvalidCredentialsException.java
     │   │           ├── repository/
     │   │           │   └── UserAccountRepository.java
     │   │           ├── security/
     │   │           │   └── JwtService.java
     │   │           └── service/
     │   │               ├── AccountService.java
     │   │               └── AuthService.java
     │   └── resources/
     │       ├── application.yml
     │       └── db/
     │           └── migration/
     │               └── V1__create_users_table.sql
     └── test/
         ├── java/
         │   └── ethiowork/
         │       └── identityservice/
         │           ├── AuthAndAccountIntegrationTest.java
         │           ├── JwtServiceTest.java
         │           └── service/
         │               ├── AccountServiceTest.java
         │               └── AuthServiceTest.java
         └── resources/
             └── application-test.yml
```

## Responsibilities
- Owns user accounts (`users` table in the dedicated `ethiowork_identity` PostgreSQL database).
- Authenticates users with email + password checked via BCrypt.
- Issues and validates stateless HS256 JWT access tokens via Spring Security OAuth2 Resource Server (`NimbusJwtEncoder` / `NimbusJwtDecoder`).
- Enforces role-based authorization (`ADMIN`, `MANAGER`, `EMPLOYEE`).
- Disallows public registration; only `ADMIN` can create or activate/deactivate accounts.
- Never exposes JPA entities or password hashes from controllers.
- Registers with Eureka as `identity-service` on port `8081`.

## Endpoints

| Method | Path | Access | Description |
| --- | --- | --- | --- |
| `POST` | `/api/auth/login` | Public | Returns JWT access token and user summary |
| `GET` | `/api/auth/me` | Authenticated | Returns current active user |
| `POST` | `/api/accounts` | `ADMIN` | Creates a new account (BCrypt-hashed password) |
| `GET` | `/api/accounts` | `ADMIN` | Paginated list, optional `role` and `active` filters |
| `GET` | `/api/accounts/{id}` | `ADMIN` | Fetch single account by UUID |
| `PATCH` | `/api/accounts/{id}/status` | `ADMIN` | Activate or deactivate an account (blocks disabling last active ADMIN) |

## Initial ADMIN Bootstrap (Dev Only)
Because public registration is disabled, set these environment variables once in your PowerShell window to seed the first `ADMIN` account:

```powershell
$env:ADMIN_BOOTSTRAP_ENABLED   = "true"
$env:ADMIN_BOOTSTRAP_FULL_NAME = "System Admin"
$env:ADMIN_BOOTSTRAP_EMAIL     = "admin@ethiowork.local"
$env:ADMIN_BOOTSTRAP_PASSWORD  = Read-Host "Choose an initial admin password (8+ chars)"
```

`AdminBootstrapRunner` runs only when `spring.profiles.active` includes `dev` (the default) **and** `ADMIN_BOOTSTRAP_ENABLED=true`. If an `ADMIN` account or the email already exists, it skips creation without overwriting anything.

## Run (Windows PowerShell)
Copy your existing Maven Wrapper `3.3.4` (`mvnw`, `mvnw.cmd`, `.mvn`) from `api-gateway/` into `identity-service/` first, start PostgreSQL (`docker compose up -d postgres-identity`), set `IDENTITY_DB_PASSWORD` and `JWT_SECRET` (32+ chars), then run:

```powershell
.\mvnw.cmd spring-boot:run
```
