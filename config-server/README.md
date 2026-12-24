# config-server

## Folder Structure

```text
config-server/
 ├── pom.xml
 ├── README.md
 └── src/
     ├── main/
     │   ├── java/
     │   │   └── ethiowork/
     │   │       └── configserver/
     │   │           └── ConfigServerApplication.java
     │   └── resources/
     │       └── application.yml
     └── test/
         └── java/
             └── ethiowork/
                 └── configserver/
                     └── ConfigServerApplicationTest.java
```

## 1. Problem it solves
Microservices should not duplicate environment-specific settings (ports, timeouts, profile rules) inside every JAR file. `config-server` serves configuration from one separate GitHub repository over HTTP so settings can change independently of code.

## 2. Main annotations
- `@SpringBootApplication`: enables Spring Boot auto-configuration and component scanning in `ethiowork.configserver`.
- `@EnableConfigServer`: turns this Spring Boot app into a Spring Cloud Config Server exposing endpoints such as `/{application}/{profile}`.

## 3. Important settings (`application.yml`)

| Property | Meaning |
| --- | --- |
| `server.port: 8888` | Standard port for Spring Cloud Config Server |
| `spring.application.name: config-server` | Name used when registering with Eureka |
| `spring.profiles.default: dev` | Activates the development profile when none is specified |
| `spring.cloud.config.server.git.uri` | Separate GitHub config repository URL (overridable via `CONFIG_REPO_URI`) |
| `spring.cloud.config.server.git.default-label` | Git branch to read (defaults to `main`) |
| `spring.cloud.config.server.git.username` / `password` | Read from `GIT_USERNAME` and `GIT_TOKEN` env vars; never hardcoded |
| `spring.cloud.config.server.git.clone-on-start: false` | Lets the server boot even if Git is temporarily unreachable; Git is queried on demand |
| `spring.cloud.config.server.git.timeout: 5` | Timeout in seconds when connecting to the Git remote |
| `management.endpoint.health.show-details: always` | **Dev only:** lets you inspect the exact error if Git fails |

## 4. Expected Structure of the Separate GitHub Config Repository
Repository: `https://github.com/AAU-CTBE-SiTE/EAD-project-eden-yirefu-ugr-2749-16-config`

```text
EAD-project-eden-yirefu-ugr-2749-16-config/
├── application.yml           # Shared non-secret defaults for all services
├── api-gateway.yml           # Default settings for api-gateway
├── api-gateway-dev.yml       # Overrides when api-gateway runs with profile=dev
├── api-gateway-docker.yml    # Overrides when api-gateway runs with profile=docker (later)
├── discovery-server.yml      # Optional settings for discovery-server
└── discovery-server-dev.yml  # Optional dev overrides for discovery-server
```

**Important:** Never store database passwords, JWT private keys, or API tokens in the GitHub config repo. Keep secrets in environment variables.

## 5. Run (Windows PowerShell)
If the repo is **private**, set credentials in this terminal only:

```powershell
$env:GIT_USERNAME = "x-access-token"
$env:GIT_TOKEN    = Read-Host "Paste GitHub token (Contents: Read only)"
.\mvnw.cmd spring-boot:run
```

Check health and config retrieval:
```powershell
Invoke-RestMethod http://localhost:8888/actuator/health
Invoke-RestMethod http://localhost:8888/api-gateway/dev | ConvertTo-Json -Depth 5
```

## 6. If it is unavailable
Because clients use `optional:configserver:...`, `discovery-server` and `api-gateway` still start with their local defaults. You lose centralized updates until Config Server recovers.

## 7. At your defense
Explain that Config Server separates configuration from code, reads from a dedicated Git repository on branch `main`, keeps secrets strictly in environment variables (`GIT_USERNAME` / `GIT_TOKEN`), and also registers with Eureka so the Gateway can reach it by name.
