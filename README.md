# Mini Bank Microservices

A test-driven banking backend built as microservices. **account-service** opens accounts and moves money between them safely under concurrency. **transfer-service** is the public entry point for transfers: it makes them idempotent, records every outcome, protects itself when account-service is slow or down, and publishes every outcome as an event (transactional outbox → Kafka). **notification-service** turns those events into customer notifications, exactly once per event.

**Stack:** Java 21 / 11 · Spring Boot 4.1.3 / 2.7.18 · Spring Data JPA · PostgreSQL 16 · Redis 7 · Kafka 3.8 (KRaft) · Keycloak 26 (OAuth2/JWT) · Flyway · Resilience4j · Testcontainers · JUnit 5 · Mockito · Docker Compose

```mermaid
flowchart LR
    C[Client] -- "POST /v1/transfers<br/>Idempotency-Key" --> T[transfer-service :8082<br/>Boot 2.7 / Java 11]
    T -- "claim key (SET NX)" --> R[(Redis)]
    T -- "transfer record" --> TDB[(transfer_db)]
    T -- "POST /v1/transfers<br/>circuit breaker, timeouts" --> A[account-service :8080<br/>Boot 4 / Java 21]
    A -- "SELECT ... FOR UPDATE" --> ADB[(account_db)]
    T -- "outbox relay" --> K{{Kafka<br/>transfer-events}}
    K --> N[notification-service :8083<br/>Boot 4, hexagonal, JdbcTemplate]
    N --> NDB[(notification_db)]
    KC[Keycloak :8180] -. "JWT (customer)" .-> C
    KC -. "client credentials (SERVICE)" .-> T
```

## Services

| Service | Status | Port | Description |
| --- | --- | --- | --- |
| account-service | v0.1.0 | 8080 | Accounts, balances, the actual money movement (Boot 4.1.3, Java 21) |
| notification-service | v0.3.0 | 8083 | Kafka consumer, idempotent; hexagonal (ports and adapters), `JdbcTemplate` + `RowMapper` (Boot 4.1.3, Java 21) |
| transfer-service | v0.3.0 | 8082 | Public transfer API: idempotency, transfer records, circuit breaker (Boot 2.7.18, Java 11, migrated later on purpose: see [MIGRATION-NOTES.md](MIGRATION-NOTES.md)) |

## How to run

**Prerequisites:** Docker Desktop (about 4 GB RAM for the full stack). For running from IntelliJ: JDK 21 (account-service) and JDK 11 (transfer-service).

**Everything in Docker** (from the repository root):

```bash
docker compose up -d --build     # postgres, redis, kafka, keycloak :8180, account-service :8080, transfer-service :8082, notification-service :8083
docker compose ps                # all containers running
docker compose logs -f transfer-service
```

Then import [`docs/mini-bank.postman_collection.json`](docs/mini-bank.postman_collection.json) into Postman and **Run collection**: it opens two accounts, transfers through transfer-service, retries with the same key and checks that the money moved exactly once.

**Infrastructure in Docker, services from IntelliJ:**

```bash
docker compose up -d postgres redis kafka keycloak
cd account-service  && ./mvnw spring-boot:run      # Windows: mvnw.cmd spring-boot:run
cd transfer-service && ./mvnw spring-boot:run      # JAVA_HOME must point to JDK 11
```

**Tests** (Docker must be running: Testcontainers starts its own Postgres and Redis):

```bash
cd account-service  && ./mvnw test
cd transfer-service && ./mvnw test
```

> [!NOTE]
> `infra/postgres/init.sql` (creates `transfer_db`) only runs on a fresh volume. If `transfer_db` is missing, run `docker compose down -v` once.

## API (account-service)

| Method | Path | Description | Success | Errors |
| --- | --- | --- | --- | --- |
| POST | `/v1/accounts` | Open an account | 201 + `Location` | 400 |
| GET | `/v1/accounts/{number}` | Get an account | 200 | 404 |
| POST | `/v1/transfers` | Transfer money between accounts | 200 | 400, 404, 409, 422 |

**Open an account**

```http
POST /v1/accounts
Content-Type: application/json

{ "customerId": "cust-001", "accountType": "SAVINGS", "initialDeposit": 1000.00 }
```

```json
{ "accountNumber": "1000000008", "balance": 1000.00, "status": "ACTIVE" }
```

**Transfer**

```http
POST /v1/transfers
Content-Type: application/json

{ "fromAccountNo": "1000000008", "toAccountNo": "1000000016", "amount": 300.00 }
```

### Errors

All errors use [RFC 9457 Problem Details](https://www.rfc-editor.org/rfc/rfc9457) with a machine-readable `code`:

```json
{ "status": 422, "title": "Unprocessable Content", "detail": "Insufficient fund: 1000000008", "code": "INSUFFICIENT_FUNDS" }
```

| Status | `code` | When |
| --- | --- | --- |
| 400 | `VALIDATION_FAILED` | Invalid request body (field errors in `errors`) |
| 400 | `INVALID_AMOUNT` | Zero, negative or below-minimum amount |
| 400 | `SAME_ACCOUNT_TRANSFER` | Source and target account are the same |
| 404 | `ACCOUNT_NOT_FOUND` | Unknown account number |
| 409 | `ACCOUNT_FROZEN` | Source or target account is frozen |
| 422 | `INSUFFICIENT_FUNDS` | Balance too low |
| 500 | `INTERNAL_ERROR` | Unexpected error (details only in server logs) |

## API (transfer-service)

| Method | Path | Description | Success | Errors |
| --- | --- | --- | --- | --- |
| POST | `/v1/transfers` | Create a transfer (header `Idempotency-Key` required) | 201 `COMPLETED`/`FAILED`, 202 `UNKNOWN` + `Location` | 400, 409, 422, 503 |
| GET | `/v1/transfers/{id}` | Get a transfer | 200 | 400, 404 |

```http
POST /v1/transfers
Idempotency-Key: 6f1c2a9e-0b7d-4d1e-9a51-3c8f2b7e4d10
Content-Type: application/json

{ "fromAccountNo": "1000000008", "toAccountNo": "1000000016", "amount": 300.00 }
```

```json
{ "id": "1b9d6bcd-bbfd-4b2d-9b5d-ab8dfbbd4bed", "status": "COMPLETED", "fromAccountNo": "1000000008",
  "toAccountNo": "1000000016", "amount": 300.00, "createdAt": "...", "updatedAt": "..." }
```

**Outcome model.** A transfer always gets a record, and its status says what is known about the money:

| Status | Meaning | HTTP |
| --- | --- | --- |
| `COMPLETED` | account-service confirmed the money moved | 201 |
| `FAILED` + `failureCode` | Refused, money did **not** move (e.g. `INSUFFICIENT_FUNDS`, `ACCOUNT_SERVICE_UNAVAILABLE`, `ACCOUNT_SERVICE_CIRCUIT_OPEN`) | 201 |
| `UNKNOWN` | Timeout or 5xx after the request was sent: the money **may** have moved. Never retried blindly; resolved by reconciliation | 202 |

**Idempotency.** The client sends a unique `Idempotency-Key` per logical transfer. Retrying with the same key and body returns the first result and never moves money twice. The same key with a different body is `422 IDEMPOTENCY_KEY_REUSED`; a retry while the first request is still running is `409 REQUEST_IN_PROGRESS`.

| Status | `code` | When |
| --- | --- | --- |
| 400 | `IDEMPOTENCY_KEY_REQUIRED` | Header missing |
| 400 | `VALIDATION_FAILED` | Invalid body, key over 64 chars, malformed id |
| 400 | `INVALID_TRANSFER` | Same source and target account |
| 404 | `TRANSFER_NOT_FOUND` | Unknown transfer id |
| 409 | `REQUEST_IN_PROGRESS` | Same key is being processed right now |
| 422 | `IDEMPOTENCY_KEY_REUSED` | Same key, different request |
| 503 | `SERVICE_UNAVAILABLE` | Redis is down (fail closed: no key claim, no transfer) |

## Events (Stage 5)

Contract: [docs/events/transfer-events.md](docs/events/transfer-events.md). Topic `transfer-events`, key = transfer id, at-least-once delivery.

```mermaid
sequenceDiagram
    participant TS as TransferService
    participant DB as transfer_db
    participant R as OutboxRelay (every 1 s)
    participant K as Kafka
    participant NS as notification-service
    TS->>DB: BEGIN; UPDATE transfer SET status; INSERT outbox_event; COMMIT
    R->>DB: SELECT ... WHERE published_at IS NULL FOR UPDATE SKIP LOCKED
    R->>K: send(key = transferId), wait for ack (acks=all)
    R->>DB: SET published_at = now(); COMMIT
    K->>NS: TransferCompleted
    NS->>NS: INSERT processed_event ON CONFLICT DO NOTHING<br/>(0 rows = duplicate, skip) + INSERT notifications, one transaction
```

| Problem | Solution |
| --- | --- |
| Dual write: DB commit succeeds, Kafka send fails (or the reverse) | **Transactional outbox**: the event row is committed with the status change; a relay publishes it later |
| Several transfer-service instances run the relay | `FOR UPDATE SKIP LOCKED`: each instance takes different rows, no double publishing in normal operation |
| Relay crashes after Kafka ack, before marking the row | Event is sent again (at-least-once) → consumer deduplicates by `eventId` |
| Order of events of one transfer (`TransferUnknown` → `TransferCompleted`) | Key = transfer id (one partition); relay sends oldest first and stops at the first failure |
| Same event delivered twice to notification-service | **Idempotent consumer**: `processed_event` primary key + `ON CONFLICT DO NOTHING`, same transaction as the notifications |
| Malformed message (poison pill) | Not retried; parked on `transfer-events.DLT`, the partition keeps flowing |
| Database blip in the consumer | Retried 3× (2 s apart), then DLT |

**notification-service layout (hexagonal):**

```text
domain/          TransferEvent, Notification, NotificationPolicy   (pure Java, business rules)
application/     NotificationService + ports
  port/in/       HandleTransferEventUseCase, FindNotificationsQuery
  port/out/      ProcessedEventStore, NotificationRepository, NotificationSender
adapter/in/      kafka/ (listener, wire format, DLT config), web/ (GET /v1/notifications)
adapter/out/     jdbc/ (NamedParameterJdbcTemplate, NotificationRowMapper), sender/ (logging)
config/          wiring + transaction boundary (the core has no Spring annotations)
```

`GET /v1/notifications?accountNo=1000000008&limit=20` returns the latest notifications, newest first.

## Security (Stage 6)

Keycloak realm `minibank` is imported on first start from [`infra/keycloak/minibank-realm.json`](infra/keycloak/minibank-realm.json). All three services are stateless **OAuth2 resource servers**: every request needs `Authorization: Bearer <JWT>`; keys come from Keycloak's JWKS endpoint, and `iss` is validated.

| User / client | Password / secret | Realm role | Can do |
| --- | --- | --- | --- |
| `alice`, `bob` (client `minibank-app`) | `alice`, `bob` | `CUSTOMER` | Open/read accounts, create/read transfers, read notifications |
| `teller` | `teller` | `ADMIN` | Read accounts, transfers, notifications |
| client `transfer-service` | `transfer-service-secret` (dev only) | `SERVICE` | `POST /v1/transfers` on account-service, nothing else |

```bash
# Get a customer token (Postman request 0 does the same)
curl -s -d grant_type=password -d client_id=minibank-app -d username=alice -d password=alice \
  http://localhost:8180/realms/minibank/protocol/openid-connect/token
```

| Rule | Why |
| --- | --- |
| account-service `POST /v1/transfers` is `SERVICE`-only | Customers cannot bypass transfer-service (idempotency, transfer record, events) |
| transfer-service authenticates **as itself** (client credentials), not by forwarding the customer token | Least privilege: a customer token can never move money on account-service |
| `anyRequest().denyAll()` | New endpoints are closed until someone opens them on purpose |
| No sessions, CSRF off | Stateless bearer tokens; no cookies, so CSRF does not apply |
| JWKS + `iss` check, no call to Keycloak per request | Services keep working if Keycloak is briefly down (keys are cached) |
| Keycloak down while transferring | `FAILED` / `SERVICE_TOKEN_UNAVAILABLE`: account-service was not called, nothing moved |

> [!NOTE]
> Known gap (next step): ownership is not checked yet. A `CUSTOMER` can read any account number. The fix is to store the Keycloak `sub` as the account owner and compare it in account-service.

## CI/CD and Kubernetes (Stage 7)

**[Jenkinsfile](Jenkinsfile)** (multibranch pipeline):

```mermaid
flowchart LR
    I[Init<br/>tag = git sha] --> T{{"Test in parallel<br/>account JDK 21 · transfer JDK 11 · notification JDK 21<br/>mvn verify incl. Testcontainers"}}
    T --> B[Build images<br/>registry/svc:sha] --> P[Push] --> D[Deploy to dev<br/>kustomize + kubectl apply<br/>rollout status]
    D --> S[Smoke test<br/>/actuator/health/readiness] --> A{Approve<br/>production}
    D -. "rollout fails" .-> U[rollout undo]
```

- Each service is tested on **its own JDK** (transfer-service still runs on 11).
- Images are tagged with the **commit id** and promoted to production unchanged (build once, deploy many).
- A deployment that does not become ready fails the build and is **rolled back** automatically.

**[k8s/](k8s/README.md)** (kustomize): `base` (Deployments + Services + ConfigMap), `dev-infra` (dev-only Postgres, Redis, Kafka, Keycloak), `overlays/dev`, `overlays/prod` (HPA, PodDisruptionBudgets, NetworkPolicy, Ingress). Probes use Spring Boot's `/actuator/health/liveness` and `/readiness`; containers run as UID 10001 with a read-only root filesystem.

```bash
docker compose build
kubectl create namespace minibank-dev
kubectl -n minibank-dev create configmap keycloak-realm --from-file=infra/keycloak/minibank-realm.json
kubectl apply -k k8s/overlays/dev
```

## Observability (Stage 8)

| Signal | What | Where |
| --- | --- | --- |
| **Logs** | Every line has `[service,correlationId]`. The id comes from the `X-Correlation-Id` header (or is created), is sent on to account-service, stored with the outbox row, put in a Kafka header and picked up by notification-service | `docker compose logs \| grep <id>` shows one transfer across all services |
| **Metrics** | Micrometer → `/actuator/prometheus`: HTTP latency histograms, JVM, plus business metrics below | Prometheus http://localhost:9090 |
| **Dashboard** | "mini-bank overview": outcomes per second, failure reasons, UNKNOWN count, circuit state, outbox backlog, latencies, 5xx, heap | Grafana http://localhost:3000 |
| **Alerts** | ServiceDown, TransfersWithUnknownOutcome, AccountServiceCircuitOpen, AccountServiceSlow, OutboxBacklog, High5xxRate | [infra/observability/alerts.yml](infra/observability/alerts.yml), Prometheus *Alerts* tab |

| Business metric (Prometheus name) | Meaning |
| --- | --- |
| `minibank_transfers_total{status, failure_code}` | Outcome of every new transfer |
| `minibank_transfers_unknown` | Transfers whose outcome is not known yet (must be 0 most of the time) |
| `minibank_account_client_seconds_bucket{outcome}` | Latency of transfer-service → account-service calls |
| `minibank_circuitbreaker_state{name}` | 0 closed, 1 open, 2 half-open |
| `minibank_outbox_pending` | Events waiting for Kafka |

Tags only use small fixed sets (status, failure code); account numbers and ids never become tags (cardinality).

## Incident lab (Stage 8)

[**INC-001: account-service answers late, transfers end in UNKNOWN**](docs/incidents/INC-001-account-service-latency.md). Switch on with `docker compose -f docker-compose.yml -f docker-compose.chaos.yml up -d account-service`, then watch the alerts and dashboard fire, diagnose it with correlation ids, and see the fix work:

```mermaid
sequenceDiagram
    participant T as transfer-service
    participant A as account-service
    T->>A: POST /v1/transfers (reference = transfer id)
    A->>A: lock rows, move money, INSERT posted_transfer, COMMIT
    A--xT: answer after 6 s (read timeout is 5 s)
    T->>T: status UNKNOWN (202), event TransferUnknown
    Note over T: TransferReconciler, 30 s later
    T->>A: same request, same reference
    A->>A: posted_transfer exists: move nothing
    A-->>T: 200 OK
    T->>T: UNKNOWN -> COMPLETED (@Version), event TransferCompleted
```

## Design decisions

| Decision | Why |
| --- | --- |
| `BigDecimal` + `NUMERIC(19,2)` for money | No floating-point rounding errors |
| Rich domain model (`Account.debit()`, `credit()`, `open()`) | Business rules live with the data they protect; no public setters |
| Pessimistic locking (`SELECT … FOR UPDATE`) on transfers | Prevents lost updates and double spending |
| Lock accounts in a fixed order (smaller number first) | Prevents deadlocks between opposite transfers |
| Account numbers from a Postgres sequence + Luhn check digit | Unique under concurrency; typos are detectable |
| Minimum deposit checked in the DTO **and** the domain | Fast 400 for API clients; rule still enforced for any other caller |
| Flyway forward-only migrations, `ddl-auto: validate` | Version-controlled schema; Hibernate never changes the database |
| Domain exceptions mapped to Problem Details | Consistent errors; no stack traces leak to clients |
| Idempotency key claimed in Redis (`SET NX` + 24 h TTL), unique DB constraint as backstop | Fast duplicate detection across instances; still correct if Redis loses a key |
| Three outcomes: `COMPLETED` / `FAILED` / `UNKNOWN` | A timeout is not a failure: the money may have moved, so it is never retried blindly |
| Connection refused → `FAILED`, read timeout / 5xx → `UNKNOWN` | Only a connect error proves the request never reached account-service |
| Resilience4j circuit breaker, API used directly | Only dependency failures open it; 4xx business refusals (insufficient funds) count as success |
| Transfer state machine in the entity (`markCompleted`, `markFailed`, `markUnknown`) | Illegal transitions (e.g. `FAILED` → `COMPLETED`) are impossible |
| transfer-service kept on Boot 2.7 / Java 11 | Deliberate legacy service for a documented two-step migration |
| `TransactionOperations` around only "save status + outbox row" | No transaction (and no DB connection) is held while waiting for account-service over HTTP |
| Event `amount` as a string | No floating-point rounding in any consumer |
| notification-service: plain JDBC, hexagonal | SQL is explicit; the core is tested with in-memory adapters in milliseconds |
| account-service transfers idempotent by `reference` (checked after the row locks) | Makes retrying an UNKNOWN transfer safe; concurrent retries are serialized by the locks |
| Reconciler re-sends instead of only asking "did it happen?" | One call gives a definitive answer: "already posted" or "posted now"; no race with a late original |
| Optimistic locking (`@Version`) on transfers, pessimistic (`FOR UPDATE`) on balances | Rare conflicts on status changes vs. hot rows where waiting is correct |

## Tests

**account-service:** 24 tests on four levels (test pyramid):

| Level | Classes | Runs against |
| --- | --- | --- |
| Domain unit | `AccountTest` | Plain Java |
| Service + database | `AccountServiceTest`, `AccountRepoTest` | Postgres (Testcontainers) |
| Concurrency | `AccountConcurrencyTest` | Postgres, parallel threads |
| Web slice | `AccountControllerTest`, `TransferControllerTest`, `SecurityConfigTest` (roles) | `@WebMvcTest` + Mockito (+ `jwt()`) |
| Idempotency | `IdempotentTransferTest` (same reference twice, in parallel, conflicting body) | Postgres |
| Chaos | `ChaosLatencyFilterTest` | Plain Java |
| End-to-end | `AccountApiEndToEndTest` (+ 401/403) | Full stack + Postgres |

Concurrency tests prove that concurrent transfers cannot overdraw an account, opposite transfers do not deadlock, and parallel account opening yields unique, Luhn-valid numbers.

**transfer-service:** 51 tests:

| Level | Classes | Runs against |
| --- | --- | --- |
| Domain unit | `TransferTest` (state machine) | Plain Java |
| Service unit | `TransferServiceTest` | Mockito |
| HTTP client | `AccountClientTest` (outcome mapping, timeouts, circuit breaker) | `@RestClientTest` + `MockRestServiceServer` |
| Web slice | `TransferControllerTest` | `@WebMvcTest` |
| Persistence | `TransferRepositoryTest` | Postgres (Testcontainers) |
| Idempotency | `TransferIdempotencyIntegrationTest` (sequential and parallel retries → one transfer) | Postgres + Redis (Testcontainers) |
| Outbox | `OutboxRelayTest`, `OutboxWriterTest` (order, retry, payload contract) | Plain Java |
| Observability | `CorrelationIdFilterTest` (log injection rejected), `TransferMetricsTest`, correlation id in `AccountClientTest` / `OutboxWriterTest` | Plain Java, `@RestClientTest` |
| Security | `SecurityConfigTest` (401/403 per role), `KeycloakRealmRoleConverterTest`, `ClientCredentialsTokenProviderTest` (grant, caching, expiry) | `@WebMvcTest` + `jwt()`, `@RestClientTest` |
| Events | `TransferEventsKafkaIntegrationTest` (transfer → outbox → Kafka) | Postgres + Redis + Kafka |
| Reconciliation | `TransferReconcilerTest` (definitive vs. not, lock lost), `TransferOptimisticLockingTest` | Mockito, Postgres |

**notification-service:**

| Level | Classes | Runs against |
| --- | --- | --- |
| Domain | `NotificationPolicyTest` | Plain Java |
| Application | `NotificationServiceTest` (duplicates ignored) | In-memory adapters |
| Kafka adapter | `TransferEventListenerTest` (contract JSON, poison pills) | Plain Java |
| Web slice | `NotificationControllerTest`, `SecurityConfigTest` | `@WebMvcTest` (+ `jwt()`) |
| JDBC slice | `JdbcAdaptersTest` (`ON CONFLICT`, RowMapper, ordering) | `@JdbcTest` + Postgres |
| End-to-end | `NotificationFlowIntegrationTest` (duplicate delivery, DLT) | Postgres + Kafka |

## Roadmap

- [x] account-service: domain, persistence, REST API, concurrency safety
- [x] transfer-service (Spring Boot 2.7 / Java 11, to be migrated): idempotency with Redis, circuit breaker
- [x] Docker images, full docker-compose stack, Postman end-to-end collection
- [x] Kafka events with the outbox pattern, notification-service
- [x] Keycloak + JWT security (resource servers, client credentials between services)
- [x] CI/CD (Jenkins), Kubernetes manifests (kustomize, probes, HPA, PDB, NetworkPolicy)
- [x] Observability: Prometheus, Grafana, alerts, MDC correlation IDs across HTTP and Kafka
- [x] Incident lab INC-001: chaos latency, alerts, idempotent reference, reconciler, optimistic locking
- [ ] AI assistant service (Spring AI)
- [ ] Migrate transfer-service to Boot 3.5, then 4.x