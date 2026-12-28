# API Gateway

## Description

API Gateway is the single entry point for all client requests in the microservice architecture. Built with **Spring
Cloud Gateway** (reactive/WebFlux), it routes traffic to downstream services, provides centralized security, rate
limiting, request/response logging, and aggregated Swagger documentation.

## Key Features

- **Dynamic Routing** — Routes requests to downstream services via Eureka service discovery (`lb://` URIs)
- **Path-Based Authentication** — Configurable `stock-exchange-auth-path-prefixes` routes token validation to
  stock-exchange-service's introspection endpoint for `/stock-exchange/` and `/inventory/` paths; all other paths use
  Keycloak introspection
- **Configurable Security** — Permitted paths externalized to `application.yml` via
  `gateway-service.security.permitted-paths` (no code changes needed to allow new endpoints)
- **Rate Limiting** — Redis-backed `RequestRateLimiter` filter (40 requests/sec replenish, 80 burst capacity)
- **Idempotency** — Duplicate `POST`/`PUT`/`PATCH`/`DELETE` requests with the same `X-Idempotency-Key` are rejected
  with `409` (see [Idempotency](#idempotency))
- **Google reCAPTCHA** — AOP-based captcha validation with `@RequiresCaptcha` annotation
- **Request/Response Logging** — Global filters for logging request and response bodies with configurable max body size
- **HTTP Request Smuggling Prevention** — Dedicated filter to block smuggling attacks
- **Authentication Filter** — Gateway-level authentication with context propagation (null-safe header handling)
- **Centralized Swagger UI** — Aggregates OpenAPI docs from all downstream services at a single URL
- **Spring Cloud Eureka Client** — Registers with Eureka for service discovery
- **OpenTelemetry Observability** — OTLP export for metrics, traces, and logs to Grafana LGTM stack; Logback appender
  integration via `InstallOpenTelemetryAppender`
- **Micrometer Tracing** — Distributed tracing with Brave bridge and Zipkin export

## Tech Stack

- Java, Spring Boot, Spring Cloud Gateway (versions: see `pom.xml`)
- Spring WebFlux (reactive)
- Redis (rate limiting, idempotency keys)
- Spring Cloud Eureka Client
- SpringDoc OpenAPI (aggregated Swagger UI)
- Micrometer Tracing (Brave) + OpenTelemetry (OTLP)
- Grafana LGTM (Loki, Grafana, Tempo, Mimir)

## Configuration

| Property                                                     | Default                                              | Description                                                 |
|--------------------------------------------------------------|------------------------------------------------------|-------------------------------------------------------------|
| `server.port`                                                | `8080`                                               | Gateway port                                                |
| `spring.data.redis.host`                                     | `localhost`                                          | Redis host (env: `REDIS_HOST`)                              |
| `spring.data.redis.port`                                     | `6379`                                               | Redis port (env: `REDIS_PORT`)                              |
| `idempotency.enabled`                                        | `true`                                               | Enables the `X-Idempotency-Key` duplicate check             |
| `gateway-service.security.permitted-paths`                   | *(see application.yml)*                              | Paths accessible without authentication                     |
| `gateway-service.security.stock-exchange-auth-path-prefixes` | `/stock-exchange/`, `/inventory/`                    | Paths routed to stock-exchange-service token introspection  |
| `gateway-service.client-id`                                  | `api-gateway-client`                                 | OAuth2 client ID (env: `CLIENT_ID`)                         |
| `gateway-service.client-secret`                              | `gateway-secret`                                     | OAuth2 client secret (env: `CLIENT_SECRET`)                 |
| `secure-service.introspection-uri`                           | `localhost:8081/.../introspect`                      | Keycloak token introspection URI (env: `INTROSPECTION_URI`) |
| `stock-exchange-service.introspection-uri`                   | `lb://stock-exchange-service/api/v1/auth/introspect` | Stock-exchange token introspection URI                      |
| `google.recaptcha.*`                                         | Configured via `.env`                                | reCAPTCHA site/secret keys                                  |
| `eureka.client.*`                                            | `localhost:8761/eureka`                              | Eureka service registry                                     |
| `management.otlp.metrics.export.url`                         | `localhost:4318/v1/metrics`                          | OTLP metrics endpoint                                       |
| `management.opentelemetry.tracing.export.otlp.endpoint`      | `localhost:4318/v1/traces`                           | OTLP traces endpoint                                        |
| `management.opentelemetry.logging.export.otlp.endpoint`      | `localhost:4318/v1/logs`                             | OTLP logs endpoint                                          |

## Process Execution Order

1. **HTTP Request Smuggling Guard** — `HttpRequestSmugglingPreventionFilter` runs first and rejects malformed
   `Content-Length` / `Transfer-Encoding` combinations with `400 Bad Request`.
2. **Security Chain Evaluation** — `SecurityWebFilterChain` checks path rules:
    - **Permitted paths** (`gateway-service.security.permitted-paths`) continue without token introspection.
    - **Protected paths** require opaque token validation.
3. **Path-Based Token Introspection** — `authenticationManagerResolver()` selects introspection target:
    - `/stock-exchange/**` and `/inventory/**` (configurable prefixes) use
      `stock-exchange-service.introspection-uri`.
    - All other protected paths use `secure-service.introspection-uri` (Keycloak), with retry/backoff support.
4. **Authentication Result** — Invalid/expired token returns `401 Unauthorized`; valid token proceeds.
5. **Gateway Global Filters**:
    - `AuthenticationFilter` (`HIGHEST_PRECEDENCE + 1`) propagates `client_id`, `userId`, and `username` to
      headers/attributes (with JWT-claim fallback), derives `api` from the path, and performs service-level access
      checks (denied requests return `403` and a maintenance page). For granted access it emits user activity logs
      (`STARTED` / `COMPLETED` / `FAILED` / `CANCELLED`).
    - Logging filters (`LoggingFilter`, `AdjustedLoggingFilter`, `GatewayGlobalFilters`) populate MDC and
      `ContextHolder`, log request/response details, and clear context after the response.
    - `IdempotencyFilter` (`HIGHEST_PRECEDENCE + 5`) rejects duplicate write requests that carry the same
      `X-Idempotency-Key` (see [Idempotency](#idempotency)).
    - `ResponseBodyCacheFilter` decorates non-streaming responses to inspect response bodies for configured error
      markers.
6. **Default Route Filters** — `StripPrefix=1`, `CacheRequestBody`, and Redis-backed `RequestRateLimiter` are applied.
7. **Routing** — Request is forwarded to the matching downstream `lb://` route.
8. **Response Return** — Response is sent back to the client through post-filter logging/context cleanup.

## Request Processing Flow

```mermaid
flowchart TD
    A[Incoming Request] --> B[HttpRequestSmugglingPreventionFilter]
    B -->|Invalid CL/TE headers| B1[400 Bad Request]
    B -->|Valid| C{Path permitted?}
    C -->|Yes| D[Skip token introspection]
    C -->|No| E{Auth path prefix match?}
    E -->|/stock - exchange/ or /inventory/| F[Stock-exchange introspection]
    E -->|Other protected paths| G[Keycloak introspection<br/>WebClient retry 3x / 3s backoff]
    F --> H{Token valid?}
    G --> H
    H -->|No| H1[401 Unauthorized]
    H -->|Yes| I[AuthenticationFilter<br/>HIGHEST_PRECEDENCE + 1]
    I --> C1{tokenAttributes complete?}
    C1 -->|Yes| J["Set client_id, userId, username headers/attributes"]
    C1 -->|Missing claims| C2[JWT payload Base64 decode fallback]
    C2 --> J
    J --> K[Derive api from path]
    K --> L{Service access allowed?}
    L -->|No| L1[User activity FAILED / ACCESS_DENIED]
    L1 --> L2[403 Forbidden + maintenance.html]
    L -->|Yes| M[User activity STARTED]
    D --> N[AdjustedLoggingFilter]
    M --> N
    N --> N1[Populate MDC and ContextHolder]
    N1 --> N2[Log request method, URI, body]
    N2 --> N3{Write method with<br/>X-Idempotency-Key?}
    N3 -->|No| O
    N3 -->|Yes| N4{Claim key in Redis<br/>SET NX}
    N4 -->|Already exists| N5[409 DUPLICATE_REQUEST]
    N4 -->|Claimed or Redis down| O[ResponseBodyCacheFilter + GatewayGlobalFilters]
    O --> P[Default filters<br/>StripPrefix + CacheRequestBody + RateLimiter]
    P --> Q[Route to downstream service]
    Q --> R{Authenticated request?}
    R -->|No| V[Clear MDC and ContextHolder]
    R -->|Yes| S{Completion}
    S -->|OK| T[User activity COMPLETED]
    S -->|Error or HTTP 4xx/5xx| U[User activity FAILED + error log]
    S -->|Cancelled| X[User activity CANCELLED]
    T --> V
    U --> V
    X --> V
    V --> W[Client Response]
```

```
┌───────────────────────────────────────────────────────────────┐
│         Incoming Request (Bearer Token on protected paths)    │
└─────────────────────────────┬─────────────────────────────────┘
                              │
                    [1] HTTP Request Smuggling Guard
                              │
                              ▼
              ┌───────────────────────────────┐
              │ HttpRequestSmugglingPrevention│
              │ Filter                        │
              │ Order: HIGHEST_PRECEDENCE     │
              └───────────┬───────────────────┘
                          │
          ┌───────────────┴───────────────┐
          │                               │
     Invalid CL/TE                   Valid headers
          │                               │
          ▼                               ▼
   ┌─────────────┐            [2] SecurityWebFilterChain
   │ Return 400  │              Path-based security check
   └─────────────┘                        │
                                          ▼
                              [3] Path Evaluation
                                          │
                  ┌───────────────────────┴───────────────────────┐
                  │                                               │
             [3a] Permitted                                  [3b] Protected
                  │                                               │
                  ▼                                               ▼
        ┌──────────────────────┐                    ┌──────────────────────────┐
        │  Permitted Paths     │                    │  Protected Paths         │
        │  - /actuator/health  │                    │  Opaque token required   │
        │  - /swagger-ui/**    │                    │                          │
        │  - forgot-password   │                    └─────────┬────────────────┘
        └──────────┬───────────┘                              │
                   │                                [4] Path-based introspection
                   │ Skip Auth                                │
                   │                      ┌───────────────────┴───────────────────┐
                   │                      │                                       │
                   │           /stock-exchange/ or /inventory/           Other protected paths
                   │                      │                                       │
                   │                      ▼                                       ▼
                   │         ┌────────────────────────┐            ┌──────────────────────────┐
                   │         │ Stock-exchange         │            │ Keycloak (SSO)           │
                   │         │ introspection          │            │ WebClient retry          │
                   │         │ lb://.../introspect    │            │ - Max retries: 3         │
                   │         └──────────┬─────────────┘            │ - Backoff: 3s            │
                   │                    │                          │ - Connection pooling     │
                   │                    │                          └────────────┬─────────────┘
                   │                    │                                       │
                   │                    └───────────────────┬───────────────────┘
                   │                                        │
                   │                            [5] Validation Result
                   │                                        │
                   │                    ┌───────────────────┴───────────────────┐
                   │                    │                                       │
                   │               [5a] Valid                              [5b] Invalid
                   │                    │                                       │
                   │                    ▼                                       ▼
                   │             ┌─────────────┐                       ┌─────────────────┐
                   │             │ Valid Token │                       │  Invalid Token  │
                   │             └──────┬──────┘                       └────────┬────────┘
                   │                    │                                       │
                   │                    │                               [6] Return Error
                   │                    │                                       │
                   │                    │                                       ▼
                   │                    │                              ┌────────────────┐
                   │                    │                              │   Return 401   │
                   │                    │                              └────────────────┘
                   │                    │
                   │        [7] AuthenticationFilter
                   │            Order: HIGHEST_PRECEDENCE + 1
                   │                    │
                   │                    ▼
                   │    ┌────────────────────────────────────────────────┐
                   │    │  [7.1] Extract claims                          │
                   │    │  ├─ tokenAttributes (introspection)            │
                   │    │  │   ├─ client_id                              │
                   │    │  │   ├─ userId                                 │
                   │    │  │   └─ username                               │
                   │    │  └─ If missing: JWT payload Base64 decode      │
                   │    │                                                │
                   │    │  [7.2] Set HTTP headers & exchange attributes  │
                   │    │  ├─ client_id                                  │
                   │    │  ├─ userId                                     │
                   │    │  └─ username                                   │
                   │    │                                                │
                   │    │  [7.3] Derive api from path                    │
                   │    │                                                │
                   │    │  [7.4] Service access check                    │
                   │    │  ├─ Denied: FAILED / ACCESS_DENIED → 403       │
                   │    │  │          + maintenance.html                 │
                   │    │  └─ Granted: user activity STARTED             │
                   │    └────────────────┬───────────────────────────────┘
                   │                     │
                   └─────────────────────┤
                                         │
                         [8] AdjustedLoggingFilter
                             Order: HIGHEST_PRECEDENCE + 1
                                         │
                                         ▼
                ┌────────────────────────────────────────────────┐
                │  [8.1] Populate MDC and ContextHolder          │
                │  ├─ client_id / username / api / session       │
                │                                                │
                │  [8.2] Log request details                     │
                │  ├─ Method / URI                               │
                │  ├─ Body (json / xml / form-urlencoded)        │
                │  └─ Status on error                            │
                │                                                │
                │  [8.3] Error handling                          │
                │  ├─ doOnError: log with context                │
                │  └─ After response: log if status is error     │
                │                                                │
                │  [8.4] IdempotencyFilter (HIGHEST_PRECEDENCE+5)│
                │  ├─ POST/PUT/PATCH/DELETE + X-Idempotency-Key  │
                │  ├─ Redis SET NX already exists → 409          │
                │  └─ 2xx/3xx keeps key; else key is released    │
                │                                                │
                │  [8.5] ResponseBodyCacheFilter +               │
                │        GatewayGlobalFilters                    │
                │                                                │
                │  [8.6] Default filters                         │
                │  ├─ StripPrefix=1                              │
                │  ├─ CacheRequestBody                           │
                │  └─ RequestRateLimiter                         │
                └────────────────┬───────────────────────────────┘
                                 │
                             [9] Route
                                 │
                                 ▼
                ┌────────────────────────────────────────────────┐
                │  Route to downstream service (lb://)           │
                │  Headers propagated automatically              │
                └────────────────┬───────────────────────────────┘
                                 │
                [10] Completion (authenticated requests only)
                                 │
              ┌──────────────────┼──────────────────┐
              │                  │                  │
              ▼                  ▼                  ▼
        COMPLETED             FAILED           CANCELLED
              │                  │                  │
              └──────────────────┼──────────────────┘
                                 │
                [11] Clear MDC and ContextHolder
                                 │
                                 ▼
                         ┌───────────────┐
                         │   Response    │
                         └───────────────┘
```

## Idempotency

Idempotency means that sending the same write request twice has the same effect as sending it once. It protects against
double clicks, client retries and network re-sends. It lives only in the gateway (`IdempotencyFilter`); downstream
services are not changed.

### How a client uses it

Add a unique `X-Idempotency-Key` header (for example a UUID) to every `POST`, `PUT`, `PATCH` or `DELETE` request that
must not run twice. Generate the value once per user action and **reuse it when retrying** that action.

```bash
curl -X POST https://<gateway>/orders-service/items \
  -H "Authorization: Bearer <token>" \
  -H "X-Idempotency-Key: 3f1c2a9e-7b1d-4c55-9a52-0d3f6f7a1b11" \
  -H "Content-Type: application/json" \
  -d '{ ... }'
```

Requests without the header are **not** protected and behave exactly as before.

### What the gateway does

| Situation                                                                         | Result                                      |
|-----------------------------------------------------------------------------------|---------------------------------------------|
| No header, `GET`/`HEAD`/`OPTIONS`, or anonymous request                           | Passes through untouched                    |
| First request with this key                                                       | Forwarded, key is locked                    |
| Same key again while the first request is still running                           | `409`, service is not called                |
| Same key again after the first request succeeded (`2xx`/`3xx`)                    | `409`, service is not called (for 24 hours) |
| Same key again after the first request failed (`4xx`/`5xx`, error, client cancel) | Forwarded again, retry is allowed           |
| Redis is slow (over 200 ms) or down                                               | Forwarded (the filter never blocks traffic) |

```
Request with X-Idempotency-Key
        │
        ▼
 Claim key in Redis (SET NX) ── already exists ──► 409 DUPLICATE_REQUEST
        │ claimed
        ▼
 Forward to downstream service
        │
        ├── 2xx / 3xx ──► keep key for 24h (later duplicates get 409)
        └── otherwise ──► delete key (client may retry)
```

Duplicate response body:

```json
{
  "success": false,
  "error": {
    "code": "DUPLICATE_REQUEST",
    "message": "This request was already received and is being or has been processed. Please do not send it again."
  }
}
```

### Details

- **Key scope:** the Redis key (`api-gateway:idempotency:<sha256>`) hashes `client_id`, `userId`, HTTP method, path,
  query string and the header value. Another user, endpoint or query string is a different key. The request body is not
  part of the key. Only the hash is stored.
- **Timings:** locked for 10 minutes while the request runs, kept for 24 hours after a success. Redis calls time out
  after 200 ms and a Redis error is only logged.
- **Order:** runs after `AuthenticationFilter`, so denied requests never claim a key.
- **Logging:** the header value is added to the MDC as `X-Idempotency-Key` and logged on rejected duplicates.
- **Switch off:** set `idempotency.enabled=false`.

### Limits

Protects against duplicates but is not exactly-once. If a service finishes the work but the response is lost, a retry
with the same key gets `409` until the key expires. A request running longer than 10 minutes loses its lock.

## Routes

| Route                          | Path Prefix                 | Target Service                      |
|--------------------------------|-----------------------------|-------------------------------------|
| `brokerage-provider`           | `/brokerage-provider/**`    | `lb://brokerage-provider`           |
| `inventory-management-service` | `/inventory/**`             | `lb://inventory-management-service` |
| `kafka-debezium-service`       | `/kafka-debezium/**`        | `lb://kafka-debezium-service`       |
| `notification-service`         | `/notification/**`          | `lb://notification-service`         |
| `openai-service`               | `/openai/**`                | `lb://openai-service`               |
| `payment-service`              | `/payment/**`               | `lb://payment-service`              |
| `student-service`              | `/student/**`               | `lb://student-service`              |
| `stock-exchange-service`       | `/stock-exchange/**`        | `lb://stock-exchange-service`       |
| `swagger-application`          | `/swagger/**`, `/gitlab/**` | `lb://swagger-application`          |

## Running

```bash
./mvnw spring-boot:run
```

## USER_ACTIVITY Logs

`USER_ACTIVITY` events are produced by `UserActivityLogger` with message `USER_ACTIVITY_EVENT`. Main fields include
`client_id`, `userId`, `username`, `api`, `status`, `httpStatus`, `durationMs`, `ipAddress`, `deviceInfo`, and
`X-Page-Url`.

Use this Elasticsearch query for local direct appender output (exact-match with `.keyword` fields):

```bash
curl -s -X GET "http://localhost:9200/logstash-api-gateway-service/_search?pretty" \
  -H "Content-Type: application/json" \
  -d '{
    "size": 20,
    "query": {
      "bool": {
        "filter": [
          { "term": { "logger_name.keyword": "USER_ACTIVITY" } },
          { "term": { "eventType.keyword": "USER_ACTIVITY_EVENT" } }
        ]
      }
    },
    "sort": [{ "@timestamp": { "order": "desc" } }]
  }'
```

If your environment writes to date-suffixed indices, use:

```bash
curl -s -X GET "http://localhost:9200/logstash-api-gateway-service-*/_search?pretty" \
  -H "Content-Type: application/json" \
  -d '{
    "size": 20,
    "query": {
      "bool": {
        "filter": [
          { "term": { "logger_name.keyword": "USER_ACTIVITY" } },
          { "term": { "eventType.keyword": "USER_ACTIVITY_EVENT" } }
        ]
      }
    },
    "sort": [{ "@timestamp": { "order": "desc" } }]
  }'
```

If no results are returned:

1. Confirm you sent a protected request that passes authentication.
2. Confirm gateway logs are being shipped to `logstash-api-gateway-service-*`.
3. Query only gateway indices (not all indices) to avoid mapping/sort conflicts.

## User Activity Publishing

`UserActivityPublisherServiceImpl` (`com.mb.apigateway.service.impl`) is called by `AuthenticationFilter` and publishes
user API activity events directly to Elasticsearch.

- **Non-blocking:** uses the reactive `WebClient` in fire-and-forget mode, so gateway request threads are never
  blocked.
- **Safe:** it never throws into the request flow. Elasticsearch errors, timeouts (`request-timeout`, default 2s per
  call) and outages are swallowed and logged at `WARN`.
- **Resilient:** a dedicated connection pool evicts idle/expired connections, and connection errors or
  `429/502/503/504` are retried with backoff. Writes use `PUT /{index}/_doc/{requestId}`, so a retry can never create
  a duplicate document.
- **Monthly indices:** `{index-prefix}-yyyy-MM` (UTC), e.g. `user-activity-2026-09`. Each index is created on first
  use with explicit mappings (`USER_ACTIVITY_INDEX_DEFINITION` in `GatewayServiceConstants`). If setup fails, the next
  event retries it.
- **Events:** `STARTED`, `COMPLETED`, `FAILED` (including `ACCESS_DENIED`) and `CANCELLED`. Each document includes
  `@timestamp`, request/user context (`client_id`, `userId`, `username`, `ipAddress`, `deviceInfo`, `X-Page-Url`) and
  timing (`startedAt`, `finishedAt`, `durationMs`, `httpStatus`).
- **Bodies (JSON only):** `requestBody` and `responseBody` are stored (not indexed, first 32768 characters) when the
  `Content-Type` is `application/json`. Downloads (`Content-Disposition: attachment`), PDF, Excel and other non-JSON
  payloads are not stored. Path variables are part of the `api` field.

### Configuration

Properties are bound by `UserActivityElasticsearchProperties`. Publishing is active only when `enabled` is `true`
**and** `base-url` is set. In production the values come from Spring Cloud Vault.

```yaml
user-activity:
  elasticsearch:
    enabled: true
    base-url: https://<es-host>.<your-domain>:9200   # https + host name from the certificate (http://localhost:9200 locally)
    username: elastic          # optional, basic auth
    password: <password>       # optional, basic auth
    index-prefix: user-activity
    ssl-certificate-verified: true  # false = trust-all (see docs/ELASTICSEARCH_TLS_FIX.md)
```

**TLS:** for `https` with `ssl-certificate-verified: true`, the client trusts the JDK CAs plus intermediates in
`src/main/resources/elasticsearch/es-ca.crt` (when Elasticsearch omits the intermediate in the TLS handshake).
With `ssl-certificate-verified: false`, certificate and hostname checks are skipped for this client only.
See [ELASTICSEARCH_TLS_FIX.md](../docs/ELASTICSEARCH_TLS_FIX.md).

### Querying Events

```bash
# List user activity indices
curl -s "http://localhost:9200/_cat/indices/user-activity-*?v&s=index"

# Latest 20 events (newest first)
curl -s -X GET "http://localhost:9200/user-activity-2026-09/_search?pretty" \
  -H "Content-Type: application/json" \
  -d '{
        "size": 20,
        "query": { "term": { "eventType": "USER_API_ACTIVITY" } },
        "sort":  [ { "@timestamp": { "order": "desc" } } ]
      }'
```

More query examples are in the Javadoc of `UserActivityPublisherServiceImpl`.

**URLs:**

- Gateway: `http://localhost:8080`
- Swagger UI: `http://localhost:8080/swagger-ui.html`
- Actuator: `http://localhost:8080/actuator`
