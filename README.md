# Mini Bank Microservices

A test-driven banking backend built as microservices. The first service, **account-service**, opens accounts and moves money between them safely under concurrency.

**Stack:** Java 21 · Spring Boot 4.1.3 · Spring Data JPA (Hibernate) · PostgreSQL 16 · Flyway · Testcontainers · JUnit 5 · Mockito · Docker Compose

## Services

| Service | Status | Port | Description |
| --- | --- | --- | --- |
| account-service | v0.1.0 | 8080 | Accounts, balances, transfers |
| transfer-service | planned | 8082 | Transfer records, idempotency (Redis), Kafka events |

## How to run

**Prerequisites:** JDK 21, Docker Desktop

```bash
# 1. Start PostgreSQL (from the repository root)
docker compose up -d

# 2. Run account-service
cd account-service
./mvnw spring-boot:run        # Windows: .\mvnw spring-boot:run

# 3. Run the tests (Docker must be running: Testcontainers starts its own Postgres)
./mvnw test                   # Windows: .\mvnw test
```

Flyway creates the schema on startup (migrations in `account-service/src/main/resources/db/migration`).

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

## Tests

24 tests on four levels (test pyramid):

| Level | Classes | Runs against |
| --- | --- | --- |
| Domain unit | `AccountTest` | Plain Java |
| Service + database | `AccountServiceTest`, `AccountRepoTest` | Postgres (Testcontainers) |
| Concurrency | `AccountConcurrencyTest` | Postgres, parallel threads |
| Web slice | `AccountControllerTest`, `TransferControllerTest` | `@WebMvcTest` + Mockito |
| End-to-end | `AccountApiEndToEndTest` | Full stack + Postgres |

Concurrency tests prove that concurrent transfers cannot overdraw an account, opposite transfers do not deadlock, and parallel account opening yields unique, Luhn-valid numbers.

## Roadmap

- [x] account-service: domain, persistence, REST API, concurrency safety
- [ ] transfer-service (Spring Boot 2.7 / Java 11, to be migrated): idempotency with Redis
- [ ] Kafka events with the outbox pattern, notification-service
- [ ] Keycloak + JWT security
- [ ] CI/CD (Jenkins), Docker images, Kubernetes manifests
- [ ] Observability: Prometheus, Grafana, MDC correlation IDs
- [ ] AI assistant service (Spring AI)