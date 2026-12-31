# discovery-server

## Folder Structure

```text
discovery-server/
 â”œâ”€â”€ pom.xml
 â”œâ”€â”€ README.md
 â””â”€â”€ src/
     â”œâ”€â”€ main/
     â”‚   â”œâ”€â”€ java/
     â”‚   â”‚   â””â”€â”€ ethiowork/
     â”‚   â”‚       â””â”€â”€ discoveryserver/
     â”‚   â”‚           â””â”€â”€ DiscoveryServerApplication.java
     â”‚   â””â”€â”€ resources/
     â”‚       â””â”€â”€ application.yml
     â””â”€â”€ test/
         â””â”€â”€ java/
             â””â”€â”€ ethiowork/
                 â””â”€â”€ discoveryserver/
                     â””â”€â”€ DiscoveryServerApplicationTest.java
```

## 1. Problem it solves
In a microservices architecture, services run on changing hosts and ports (especially inside Docker containers). Eureka acts like a live phone book: each service registers its name and address, and callers look services up by name (such as `lb://config-server`).

## 2. Main annotations
- `@SpringBootApplication`: starts Spring Boot auto-configuration and component scanning in `ethiowork.discoveryserver`.
- `@EnableEurekaServer`: activates the Netflix Eureka registry server and its web dashboard at `http://localhost:8761`.

## 3. Important settings (`application.yml`)

| Property | Meaning |
| --- | --- |
| `server.port: 8761` | Standard Eureka port |
| `spring.application.name: discovery-server` | Application identifier |
| `spring.config.import: optional:configserver:...` | Reads centralized config if Config Server is running; starts normally if not |
| `eureka.client.register-with-eureka: false` | Prevents the registry server from registering with itself |
| `eureka.client.fetch-registry: false` | Prevents the registry server from trying to download a registry from itself |
| `eureka.server.enable-self-preservation: false` | **Dev only:** cleans up stopped local services quickly |

## 4. Run (Windows PowerShell)
```powershell
.\mvnw.cmd spring-boot:run
```

Dashboard URL: `http://localhost:8761`
Health URL: `http://localhost:8761/actuator/health`

## 5. If it is unavailable
New services cannot register and callers cannot discover *new* service addresses. Already-fetched registry caches allow short-lived calls until they expire.

## 6. At your defense
Explain why `register-with-eureka` and `fetch-registry` are both `false`, why `enable-self-preservation` is turned off only in `dev`, and note that Eureka showing a service as `UP` proves registrationâ€”not that the service's own dependencies (like Config Server's GitHub repo) are healthy.
