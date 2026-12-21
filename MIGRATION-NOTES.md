# Migration notes: transfer-service (Boot 2.7 / Java 11 → Boot 4 / Java 21)

transfer-service starts on Spring Boot 2.7.18 and Java 11 on purpose, to practise a real two-hop migration later:
Boot 2.7 → 3.5 (Java 17), then 3.5 → 4.x (Java 21). Every legacy choice is logged here as it is made.

## Legacy choices to migrate

| Area | Boot 2.7 / Java 11 (now) | Target (Boot 4 / Java 21) | Found in |
| --- | --- | --- | --- |
| Persistence API | `javax.persistence.*` | `jakarta.persistence.*` | entities |
| Validation API | `javax.validation.*` | `jakarta.validation.*` | DTOs, controllers |
| Redis properties | `spring.redis.*` | `spring.data.redis.*` | application.yml |
| Testcontainers wiring | `@DynamicPropertySource` | `@ServiceConnection` | AbstractIntegrationTest |
| Testcontainers version | 1.21.4 (1.x line) | 2.x (new module packages) | pom.xml |
| Mocking Spring beans | `@MockBean` | `@MockitoBean` | tests |
| HTTP client | `RestTemplate` | `RestClient` | AccountClient |
| DTOs | Classes with getters (no records in Java 11) | Records | dto package |
| Strings | Concatenation (no text blocks in Java 11) | Text blocks | tests |
| Hibernate | 5.6 | 7.x | ORM |
| Flyway | 8.5 (warns that Postgres 16 is newer than it officially supports) | Current Flyway + `spring-boot-starter-flyway` | pom.xml |
| HTTP status names | `HttpStatus.UNPROCESSABLE_ENTITY` (422) | `HttpStatus.UNPROCESSABLE_CONTENT` | AccountClientTest |
| Error status code | `HttpStatusCodeException.getRawStatusCode()` | `getStatusCode().value()` | AccountClient |
| HTTP client tests | `@RestClientTest` + `MockRestServiceServer` on `RestTemplate` | same idea, bound to `RestClient` | AccountClientTest |
| Resilience4j | 1.7.1 (`resilience4j-circuitbreaker`, last line for Java 8/11) | 2.x (Java 17+), optionally `resilience4j-spring-boot3` | pom.xml, ResilienceConfig |
| Kafka client | spring-kafka 2.8 (`KafkaTemplate.send` returns `ListenableFuture`) | spring-kafka 4.x (`CompletableFuture`), `spring-boot-starter-kafka` | KafkaEventPublisher, pom.xml |
| Testcontainers Kafka | artifact `org.testcontainers:kafka` | artifact `testcontainers-kafka` (same class `org.testcontainers.kafka.KafkaContainer`) | pom.xml |
| Security DSL | Spring Security 5.7: `antMatchers(...)`, `csrf(c -> c.disable())` | Security 6/7: `requestMatchers(...)`, `csrf(AbstractHttpConfigurer::disable)` | SecurityConfig |
| Resource server starter | `spring-boot-starter-oauth2-resource-server` | `spring-boot-starter-security-oauth2-resource-server` (Boot 4 name) | pom.xml |
| Service token | Hand-written client-credentials call with `RestTemplate` + cache | `OAuth2ClientHttpRequestInterceptor` on `RestClient` (Security 6.4+) | ClientCredentialsTokenProvider |
| Servlet API | `javax.servlet.*` (CorrelationIdFilter) | `jakarta.servlet.*` | observability |
| Metrics API | Micrometer 1.9 `Timer`/`Counter` | Micrometer 1.13+ Observation API (`@Observed`), optional | AccountClient, TransferMetrics |
| Docker base image | `maven:3.9-eclipse-temurin-11`, `eclipse-temurin:11-jre` | `-21` images | Dockerfile |
| Error responses | Hand-written `ApiError` class (Spring 5 has no ProblemDetail) | Spring 6 `ProblemDetail`, same JSON shape | GlobalExceptionHandler |

## Log

| Date | Change | Problem hit | Fix |
| --- | --- | --- | --- |
| 2026-12-19 | Created transfer-service on Boot 2.7.18 / Java 11 | | |
| 2026-12-20 | Step 5: AccountClient (RestTemplate) + outcome mapping | Java 11 has no switch expressions or records | Classic `switch` with `break`; result as a final class |
| 2026-12-20 | Step 6: circuit breaker around AccountClient | `@CircuitBreaker` only counts exceptions, but 4xx business refusals must not count | Used the CircuitBreaker API directly: `tryAcquirePermission` + `onSuccess`/`onError` by outcome |
| 2026-12-20 | Step 7: REST API (POST/GET /v1/transfers) | No `ProblemDetail` in Spring 5; no text blocks for JSON in tests | `ApiError` class with the same fields; escaped JSON strings |
| 2026-12-21 | Step 8: Dockerfile + docker-compose | Boot 2.7 reads `spring.redis.host`, Boot 3+ reads `spring.data.redis.host` | Compose sets `SPRING_REDIS_HOST`; rename to `SPRING_DATA_REDIS_HOST` during the migration |
| 2026-12-21 | Stage 5: transactional outbox + relay to Kafka | `@Transactional` on a method that also does HTTP would hold a DB connection during the call | `TransactionOperations` around only the final save + outbox insert; `withoutTransaction()` in unit tests |
| 2026-12-21 | Stage 6: Keycloak JWT + client credentials | `instanceof` pattern matching is Java 16+ | Classic `instanceof` + cast in KeycloakRealmRoleConverter |
| 2026-12-21 | Stage 8: metrics, correlation ids, reconciler, `@Version` | Micrometer 1.9 (Boot 2.7) has no Observation API; `javax.servlet` filter | Plain `Timer`/`Counter`; filter moves to `jakarta.servlet` in the migration |
