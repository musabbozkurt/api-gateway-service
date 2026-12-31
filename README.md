<!-- TABLE OF CONTENTS -->
<details open="open">
  <summary><h2 style="display: inline-block">Table of Contents</h2></summary>
  <ol>
    <li>
      <a href="#summary">Summary</a>
      <ul>
        <li><a href="#services">Services</a></li>
        <li><a href="#features">Features</a></li>
      </ul>
    </li>
    <li>
      <a href="#getting-started">Getting Started</a>
      <ul>
        <li><a href="#prerequisites">Prerequisites</a></li>
        <li><a href="#installation">Installation</a></li>
      </ul>
    </li>
    <li><a href="#references">References</a></li>
  </ol>
</details>

---

<!-- SUMMARY -->

## Summary

- `api-gateway-service` project established by combination of the following services and features

### Services

Each module is zipped by the `Package Modules` workflow on every push to `main`
(or run it manually from the Actions tab).

| Module                       | Zip (prebuilt release asset)                                                                                                 | Any folder, any branch                                                                                                                           | Clone only this module                       |
|------------------------------|------------------------------------------------------------------------------------------------------------------------------|--------------------------------------------------------------------------------------------------------------------------------------------------|----------------------------------------------|
| api-gateway                  | [zip](https://github.com/musabbozkurt/api-gateway-service/releases/download/modules-latest/api-gateway.zip)                  | [download](https://download-directory.github.io/?url=https://github.com/musabbozkurt/api-gateway-service/tree/main/api-gateway)                  | [clone](#clone-api-gateway)                  |
| brokerage-provider           | [zip](https://github.com/musabbozkurt/api-gateway-service/releases/download/modules-latest/brokerage-provider.zip)           | [download](https://download-directory.github.io/?url=https://github.com/musabbozkurt/api-gateway-service/tree/main/brokerage-provider)           | [clone](#clone-brokerage-provider)           |
| inventory-management-service | [zip](https://github.com/musabbozkurt/api-gateway-service/releases/download/modules-latest/inventory-management-service.zip) | [download](https://download-directory.github.io/?url=https://github.com/musabbozkurt/api-gateway-service/tree/main/inventory-management-service) | [clone](#clone-inventory-management-service) |
| kafka-debezium-service       | [zip](https://github.com/musabbozkurt/api-gateway-service/releases/download/modules-latest/kafka-debezium-service.zip)       | [download](https://download-directory.github.io/?url=https://github.com/musabbozkurt/api-gateway-service/tree/main/kafka-debezium-service)       | [clone](#clone-kafka-debezium-service)       |
| mb-modulith                  | [zip](https://github.com/musabbozkurt/api-gateway-service/releases/download/modules-latest/mb-modulith.zip)                  | [download](https://download-directory.github.io/?url=https://github.com/musabbozkurt/api-gateway-service/tree/main/mb-modulith)                  | [clone](#clone-mb-modulith)                  |
| notification-service         | [zip](https://github.com/musabbozkurt/api-gateway-service/releases/download/modules-latest/notification-service.zip)         | [download](https://download-directory.github.io/?url=https://github.com/musabbozkurt/api-gateway-service/tree/main/notification-service)         | [clone](#clone-notification-service)         |
| openai-service               | [zip](https://github.com/musabbozkurt/api-gateway-service/releases/download/modules-latest/openai-service.zip)               | [download](https://download-directory.github.io/?url=https://github.com/musabbozkurt/api-gateway-service/tree/main/openai-service)               | [clone](#clone-openai-service)               |
| payment-service              | [zip](https://github.com/musabbozkurt/api-gateway-service/releases/download/modules-latest/payment-service.zip)              | [download](https://download-directory.github.io/?url=https://github.com/musabbozkurt/api-gateway-service/tree/main/payment-service)              | [clone](#clone-payment-service)              |
| post-quantum-crypto-service  | [zip](https://github.com/musabbozkurt/api-gateway-service/releases/download/modules-latest/post-quantum-crypto-service.zip)  | [download](https://download-directory.github.io/?url=https://github.com/musabbozkurt/api-gateway-service/tree/main/post-quantum-crypto-service)  | [clone](#clone-post-quantum-crypto-service)  |
| service-registry             | [zip](https://github.com/musabbozkurt/api-gateway-service/releases/download/modules-latest/service-registry.zip)             | [download](https://download-directory.github.io/?url=https://github.com/musabbozkurt/api-gateway-service/tree/main/service-registry)             | [clone](#clone-service-registry)             |
| spring-config-server         | [zip](https://github.com/musabbozkurt/api-gateway-service/releases/download/modules-latest/spring-config-server.zip)         | [download](https://download-directory.github.io/?url=https://github.com/musabbozkurt/api-gateway-service/tree/main/spring-config-server)         | [clone](#clone-spring-config-server)         |
| stock-exchange-service       | [zip](https://github.com/musabbozkurt/api-gateway-service/releases/download/modules-latest/stock-exchange-service.zip)       | [download](https://download-directory.github.io/?url=https://github.com/musabbozkurt/api-gateway-service/tree/main/stock-exchange-service)       | [clone](#clone-stock-exchange-service)       |
| student-service              | [zip](https://github.com/musabbozkurt/api-gateway-service/releases/download/modules-latest/student-service.zip)              | [download](https://download-directory.github.io/?url=https://github.com/musabbozkurt/api-gateway-service/tree/main/student-service)              | [clone](#clone-student-service)              |
| swagger-application          | [zip](https://github.com/musabbozkurt/api-gateway-service/releases/download/modules-latest/swagger-application.zip)          | [download](https://download-directory.github.io/?url=https://github.com/musabbozkurt/api-gateway-service/tree/main/swagger-application)          | [clone](#clone-swagger-application)          |

### Clone only this module (sparse checkout)

Click **clone** in the table above (or expand a module below), then use the copy button on its code block (requires Git
2.25+).

<details><summary>api-gateway</summary>

#### clone-api-gateway

```bash
git clone --depth 1 --filter=blob:none --sparse https://github.com/musabbozkurt/api-gateway-service.git && cd api-gateway-service && git sparse-checkout set api-gateway
```

</details>

<details><summary>brokerage-provider</summary>

#### clone-brokerage-provider

```bash
git clone --depth 1 --filter=blob:none --sparse https://github.com/musabbozkurt/api-gateway-service.git && cd api-gateway-service && git sparse-checkout set brokerage-provider
```

</details>

<details><summary>inventory-management-service</summary>

#### clone-inventory-management-service

```bash
git clone --depth 1 --filter=blob:none --sparse https://github.com/musabbozkurt/api-gateway-service.git && cd api-gateway-service && git sparse-checkout set inventory-management-service
```

</details>

<details><summary>kafka-debezium-service</summary>

#### clone-kafka-debezium-service

```bash
git clone --depth 1 --filter=blob:none --sparse https://github.com/musabbozkurt/api-gateway-service.git && cd api-gateway-service && git sparse-checkout set kafka-debezium-service
```

</details>

<details><summary>mb-modulith</summary>

#### clone-mb-modulith

```bash
git clone --depth 1 --filter=blob:none --sparse https://github.com/musabbozkurt/api-gateway-service.git && cd api-gateway-service && git sparse-checkout set mb-modulith
```

</details>

<details><summary>notification-service</summary>

#### clone-notification-service

```bash
git clone --depth 1 --filter=blob:none --sparse https://github.com/musabbozkurt/api-gateway-service.git && cd api-gateway-service && git sparse-checkout set notification-service
```

</details>

<details><summary>openai-service</summary>

#### clone-openai-service

```bash
git clone --depth 1 --filter=blob:none --sparse https://github.com/musabbozkurt/api-gateway-service.git && cd api-gateway-service && git sparse-checkout set openai-service
```

</details>

<details><summary>payment-service</summary>

#### clone-payment-service

```bash
git clone --depth 1 --filter=blob:none --sparse https://github.com/musabbozkurt/api-gateway-service.git && cd api-gateway-service && git sparse-checkout set payment-service
```

</details>

<details><summary>post-quantum-crypto-service</summary>

#### clone-post-quantum-crypto-service

```bash
git clone --depth 1 --filter=blob:none --sparse https://github.com/musabbozkurt/api-gateway-service.git && cd api-gateway-service && git sparse-checkout set post-quantum-crypto-service
```

</details>

<details><summary>service-registry</summary>

#### clone-service-registry

```bash
git clone --depth 1 --filter=blob:none --sparse https://github.com/musabbozkurt/api-gateway-service.git && cd api-gateway-service && git sparse-checkout set service-registry
```

</details>

<details><summary>spring-config-server</summary>

#### clone-spring-config-server

```bash
git clone --depth 1 --filter=blob:none --sparse https://github.com/musabbozkurt/api-gateway-service.git && cd api-gateway-service && git sparse-checkout set spring-config-server
```

</details>

<details><summary>stock-exchange-service</summary>

#### clone-stock-exchange-service

```bash
git clone --depth 1 --filter=blob:none --sparse https://github.com/musabbozkurt/api-gateway-service.git && cd api-gateway-service && git sparse-checkout set stock-exchange-service
```

</details>

<details><summary>student-service</summary>

#### clone-student-service

```bash
git clone --depth 1 --filter=blob:none --sparse https://github.com/musabbozkurt/api-gateway-service.git && cd api-gateway-service && git sparse-checkout set student-service
```

</details>

<details><summary>swagger-application</summary>

#### clone-swagger-application

```bash
git clone --depth 1 --filter=blob:none --sparse https://github.com/musabbozkurt/api-gateway-service.git && cd api-gateway-service && git sparse-checkout set swagger-application
```

</details>

### Features

   ```
    * Spring Cloud Gateway
    * SpringDoc Swagger
    * Event Driven Architecture with RabbitMQ
    * Event Driven Architecture with Apache Kafka (notification-service)
    * micrometer-tracing dependencies to track the logs
    * OpenTelemetry (OTLP) export for metrics, traces, and logs to Grafana LGTM stack
    * Postman collection to test by using Postman
    * Keycloak integration is completed under the payment-service
    * Feign Client secure call with Keycloak integration is completed under the student-service
    * MDC was added to improve logging between microservices
    * Google reCAPTCHA was added to secure endpoint calls
    * HCaptcha repo migration is completed under the student-service
    * openai-service repo migration is completed
    * Spring Cloud Eureka Server and Client integrations are completed with service-registry repo
    * KubernetesDeploymentGuide.md is added
    * Spring Config Server integration is completed with git version control
    * notification-service with Email, SMS (DummySms), Push (Firebase FCM + SSE) and Kafka-based notification support
    * Configurable security permitted paths via application.yml (gateway-service.security.permitted-paths)
    * Multi-application Firebase push notification support in notification-service
    * Gitlab bulk operations (Feign client) live in swagger-application under `/gitlab/**`
    * kafka-debezium-service repo migration is completed for CDC with Debezium, Kafka cluster, PostgreSQL, and Oracle
    * brokerage-provider repo migration is completed
    * stock-exchange-service repo migration is completed
    * inventory-management-service repo migration is completed
    * post-quantum-crypto-service — ML-KEM encryption and ML-DSA signatures (gateway route `/post-quantum-crypto/**`)
    * mb-modulith — Spring Modulith monolith (multi-domain APIs, per-module Flyway, Eureka client, gateway route `/modulith/**`)
   ```

---

<!-- GETTING STARTED -->

## Getting Started

- To get a local copy up and running please follow these steps

---

### Versions (single sources)

- **Java:** [`.java-version`](.java-version) drives CI (`setup-java`) and the build scripts. When upgrading Java, also
  update `java.version` in each `pom.xml` and the `maven:...-temurin-<version>-...` image tag and `JAVA_HOME` path in
  each `Dockerfile`.
- **Spring Boot / Spring Cloud:** defined only in each module's `pom.xml` (kept current by `versions-maven-plugin`).
  READMEs intentionally do not repeat version numbers.

---

### Prerequisites

- Followings should be installed and links for how to install them
  ####
    * Java (version in [ `.java-version`](.java-version))
        * [How to install Java](https://java.com/en/download/help/download_options.html)
        * Set `JAVA_HOME` -> `export JAVA_HOME=$(/usr/libexec/java_home -v "$(cat .java-version)")`
    * Maven [How to install Maven](https://maven.apache.org/install.html)
    * Docker [How to install Docker](https://docs.docker.com/get-docker)
    * [Postman](https://www.postman.com/downloads/) can be installed (OPTIONAL),
      follow [how to import postman collection](https://learning.postman.com/docs/getting-started/importing-and-exporting-data/#importing-postman-data)
      to import files that are under the [postman_collection](docs/postman_collection) folder
  ####
    * Create a new secret key via [this url](https://platform.openai.com/account/api-keys), copy the value, and add it
      as `YOUR_API_KEY_HERE` value in the [.env](.env)
  ####
    * Google reCAPTCHA installation (OPTIONAL)
        * Log in to the https://www.google.com/recaptcha/admin/create
        * Fill the necessary fields.
            * [This url](https://examples.javacodegeeks.com/wp-content/uploads/2020/12/springboot-google-captcha-google-config-img1.jpg)
              can guide you
        * Copy `SITE_KEY` and `SECRET_KEY` and add them into related fields that are in the [.env](.env)
  ####
    * HCaptcha integration was implemented in 4 different ways
      in [HCaptchaController.java](student-service/src/main/java/com/mb/studentservice/api/controller/HCaptchaController.java)
      (OPTIONAL)

---

### Installation

1. Clone the repo
   ```sh
    git clone https://github.com/musabbozkurt/api-gateway-service.git
   ```

####

2. Run all services

    - (OPTION 1 — full Compose stack, includes **mb-modulith** on port **8090**)
        - Run `docker compose --profile start_application up -d --build` in the repo root
          ([docker-compose.yml](docker-compose.yml))
        - Shared Postgres
          runs [mb-modulith/docker/postgres/01-init-mb-modulith.sh](mb-modulith/docker/postgres/01-init-mb-modulith.sh)
          **once** on a **new** `postgres_data` volume (creates database `mb_modulith` and user `mb`). If the volume
          already existed, create that database manually or recreate the volume.
    - (OPTION 2 — IDE / Maven per microservice)
        1. Enable [spring.docker.compose](api-gateway/src/main/resources/application.yml) property and just
           run [ApiGatewayApplication.java](api-gateway/src/main/java/com/mb/apigateway/ApiGatewayApplication.java) to
           install RabbitMQ, PostgreSQL and Keycloak
        2. Run `mvn clean install` or `mvn clean package` or `./mvnw clean install` or `./mvnw clean package` command
           under each service's directory or run [build-all.sh](docs/scripts/build-all.sh)
           or [run-all-mvn-in-parallel.sh](docs/scripts/run-all-mvn-in-parallel.sh)
           or [run-all-mvn-in-parallel-with-wait.sh](docs/scripts/run-all-mvn-in-parallel-with-wait.sh) script to build
           all services
        3. Run `mvn spring-boot:run` or `./mvnw spring-boot:run` under each service's directory

####

3. Log in to http://localhost:9090/admin with `username`: `admin` and `password`: `admin`
    1. `Create realm` --> Import [mb-realm-export.json](docs/keycloak/mb-realm-export.json)
    2. `Clients` --> `api-gateway-client` --> `Credentials` --> `Regenerate` copy the value and add it as
       `PAYMENT_CLIENT_SECRET_ENV` value in the [.env](.env)
    3. `Users` --> `Add user` --> `Username` --> `developer`
    4. `Users` --> `developer` --> `Credentials` --> `Set password` to `test` and turn off `Temporary` toggle
    5. `Users` --> `developer` --> `Role Mapping` --> `Assign role` add `admin` role
    6. Restart `student-service` to fetch `PAYMENT_CLIENT_SECRET`

####

4. Additional information to access endpoints, swagger and actuator

    * Swagger: http://localhost:8080/swagger-ui.html
        * Open `Swagger` --> select `Payment Service` definition --> Click `Authorize`
            1. Enter the following credentials into the pop-up window
                 1. `username`: `developer`
                 2. `password`: `test`
                 3. `client_id`: `api-gateway-client`
                 4. `client_secret`: `PAYMENT_CLIENT_SECRET_ENV` value in the [.env](.env)
            2. ![img.png](img.png)
            3. Click `Authorize` to get token
            4. Click `Close` and test the services
    * Actuator: http://localhost:8080/actuator
    * Eureka: http://localhost:8761/
    * RabbitMQ Management: http://localhost:15673/ with `username`: `guest` and `password`: `guest`
    * PostgreSQL (shared microservices DB): `jdbc:postgresql://localhost:5433/postgres` with `username`: `postgres` and
      `password`: `postgres`
    * PostgreSQL (mb-modulith): `jdbc:postgresql://localhost:5433/mb_modulith` with `username`: `mb` and `password`:
      `mb` (after init script or manual create)
    * Redis: http://localhost:6379/
    * RedisInsight: http://localhost:5540/
    * Zipkin: http://localhost:9411/
    * Grafana: http://localhost:3001/ with `username`: `admin` and `password`: `admin`
    * Prometheus: http://localhost:9091/graph
    * Kafka UI: http://localhost:9999/
    * spring-config-server
        * Health: http://localhost:8888/actuator/health
        * Config for swagger-application: http://localhost:8888/swagger-application/development/main
    * Mailpit UI: http://localhost:8025/
        * username: admin
        * password: admin
        * Mailpit is a local SMTP server for testing email sending functionality without actually sending emails to real
          addresses. It captures and displays emails sent by the application, allowing developers to verify email
          content and functionality during development.
    * Debezium Connectors: http://localhost:8087/connectors

####

5. [Kubernetes Deployment Guide](KubernetesDeploymentGuide.md) (OPTIONAL)

####

6. Check `docker-compose.yml` image versions (manual)

    - Linux / macOS / Windows Git Bash / WSL:
      `./docs/scripts/check-compose-image-updates.sh`
    - Windows CMD / PowerShell:
      `.\docs\scripts\check-compose-image-updates.cmd` or `.\docs\scripts\check-compose-image-updates.ps1`
    - Fail if anything is outdated or uses a floating tag (`latest` / `master`):
      `./docs/scripts/check-compose-image-updates.sh --fail-on-outdated`
    - Preview upgrades (no file changes):
      `./docs/scripts/check-compose-image-updates.sh --dry-run`
    - Apply OUTDATED bumps to `docker-compose.yml` (creates `.bak` backup):
      `./docs/scripts/check-compose-image-updates.sh --apply`
    - CI runs the same check in the Java CI workflow (`check_compose_images`).
    - Automated upgrades (Maven + Compose) run weekly via `.github/workflows/dependency-update.yml`.

####

---

<!-- REFERENCES -->

## References

* [References](References.md)
* [KEYCLOAK_FLOW.md](docs/keycloak/KEYCLOAK_FLOW.md)

---
