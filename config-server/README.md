# config-server

Centralized Spring Cloud Config Server (`8888`).

## Profiles
- Default profile: `dev,native` serving files from `config-server/local-config/`:
  - `app-dev.yml`
  - `identity-service-dev.yml`
  - `work-management-service-dev.yml`
- Optional Git profile (`--spring.profiles.active=git`): reads from `${CONFIG_REPO_URI}` using `${GIT_USERNAME}` and `${GIT_TOKEN}` (unverified pending private GitHub repository approval).
