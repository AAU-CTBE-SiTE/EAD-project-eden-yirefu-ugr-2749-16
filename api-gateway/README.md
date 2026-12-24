# api-gateway

## Folder Structure

```text
api-gateway/
 ├── pom.xml
 ├── README.md
 └── src/
     ├── main/
     │   ├── java/
     │   │   └── ethiowork/
     │   │       └── apigateway/
     │   │           └── ApiGatewayApplication.java
     │   └── resources/
     │       └── application.yml
     └── test/
         └── java/
             └── ethiowork/
                 └── apigateway/
                     └── ApiGatewayTest.java
```

## 1. Problem it solves
Clients (the React frontend and Postman) need one stable address instead of calling every microservice port directly. The Gateway forwards each request to the right service found via Eureka, applies timeouts, and is where centralized JWT validation and CORS will be added in a later task.

## 2. Main annotations
- `@SpringBootApplication`: starts Spring Boot auto-configuration and component scanning in `ethiowork.apigateway`.
- No extra `@EnableDiscoveryClient` annotation is required; adding `spring-cloud-starter-netflix-eureka-client` and `spring-cloud-starter-gateway-server-webmvc` auto-configures discovery and routing.

## 3. Important settings (`application.yml`)

| Property | Meaning |
| --- | --- |
| `server.port: 8080` | Single public entry point |
| `spring.config.import` | Loads config from Config Server if available |
| `spring.http.clients.connect-timeout: 2s` | Stop waiting if a TCP connection takes longer than 2 seconds |
| `spring.http.clients.read-timeout: 10s` | Stop waiting if a downstream reply takes longer than 10 seconds (AI routes will override/need more later) |
| `routes[].id: config-health` | Test route proving Eureka discovery works today |
| `uri: lb://config-server` | Look up `config-server` in Eureka and load-balance across instances |
| `predicates: Path=/internal/config-health` | Incoming path that matches this route |
| `filters: SetPath=/actuator/health` | Path forwarded to `config-server` |
| `registry-fetch-interval-seconds: 5` | **Dev only:** refresh Eureka list every 5 seconds |
| `info.config-message` | Demo value you can override in GitHub config repo to show live `/actuator/refresh` |

## 4. Preparing for JWT Security and CORS (Later Task)
- **CORS:** Will be configured once in the Gateway for the React frontend origin only (not duplicated in every service).
- **JWT validation:** Spring Security OAuth2 Resource Server + revocation-version sync (per Requirements v0.6 NFR-SEC-06 to NFR-SEC-09) will be added once Identity Service exists.
- **Implemented route:** `identity-service` (`lb://identity-service`) handles `/api/auth/**` and `/api/accounts/**`. Spring Cloud Gateway Server WebMVC forwards the `Authorization: Bearer <token>` header automatically.
- **Future routes:** Add `work-management-service` and `ai-service` under `spring.cloud.gateway.server.webmvc.routes` once those services are created.

## 5. Run (Windows PowerShell)
```powershell
.\mvnw.cmd spring-boot:run
```

Health URL: `http://localhost:8080/actuator/health`
Discovery proof URL: `http://localhost:8080/internal/config-health`

## 6. If it is unavailable
Clients cannot reach the single entry point on port `8080`. Backend services, Eureka, and Config Server continue running independently.

## 7. At your defense
Explain why Spring Cloud 2025.1 uses `spring-cloud-starter-gateway-server-webmvc` and `spring.http.clients.*` timeouts, why the test route forwards only `/actuator/health` (not raw config settings), and how `lb://` eliminates hardcoded ports.
