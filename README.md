# Family Budget (budget)

Modular monolith built with Domain-Driven Design. Bounded contexts: `accounts`, `budgets`, `transactions`, plus `shared` (Money, UserId, DomainEvent, AggregateRoot, StoredEvent; all in `shared/domain`).
Each context has `domain/`, `application/`, `api/`, `infrastructure/`. The entry point `budget.BudgetApplication` sits at the project root.

## Pinned versions
| Tool | Version | Where pinned |
|---|---|---|
| Java | 25 (Temurin) | `.java-version`, `.tool-versions`, `pom.xml`, enforcer rule, CI image |
| Maven | 3.9.11 | `.mvn/wrapper/maven-wrapper.properties`, `.tool-versions`, CI image |
| Spring Boot | 4.2.0 | `pom.xml` |
| MongoDB / PostgreSQL / Kafka | 7.0.14 / 16.4 / cp-kafka 7.7.1 | `docker-compose.yml`, CI |

## Build, run, test
```bash
docker compose up -d          # MongoDB, PostgreSQL, Kafka (KRaft); wait for healthy: docker compose ps
./mvnw -DskipTests package    # build only
./mvnw verify                 # unit tests (*Test) + integration tests (*IT); needs docker compose up
./mvnw spring-boot:run        # run the app on :8080
curl -sf http://localhost:8080/health   # {"status":"UP"}
```

## Configuration (environment variables, local defaults)
`MONGO_URI` (mongodb://localhost:27017/budget), `POSTGRES_URL` (postgresql://localhost:5432/budget), `POSTGRES_USER` / `POSTGRES_PASSWORD` (budget / budget, local-dev defaults), `KAFKA_BOOTSTRAP_SERVERS` (localhost:9094).

## Tests
- `./mvnw test`: fast domain/application unit tests only (no Docker, no database). Everything tagged `integration` is excluded.
- `./mvnw verify`: also runs the integration tests (failsafe, JUnit tag `integration`): `*IT` plus `AccountConcurrencyTest`.
- Event-store integration tests run against a real, throwaway MongoDB. With Docker available they start a
  `mongo:7.0.14` container via Testcontainers; in CI (job container without a Docker socket) they use the CI
  MongoDB service with a random database name (`budget.support.MongoIntegrationTest`).

## Accounts (Lab 2)
Event-sourced `Account` aggregate (`openAccount`, `deposit`, `withdraw`; state only changes through the private
`apply`/`when` handlers), `AccountEventStoreRepository` port with a MongoDB implementation (`account_events`,
unique index on `(aggregateId, sequenceNumber)`, application-side sequence numbers, `expectedVersion` optimistic
concurrency), and `AccountService` (load -> execute -> save).

## Accounts query model and REST API (Lab 3)
CQRS cycle: `POST /accounts` -> `AccountService` (aggregate + MongoDB events) -> `AccountsProjectionHandler`
(application, only depends on the `AccountProjectionStore` port) -> PostgreSQL `accounts_projection`
(`db/schema.sql`, created at startup) -> `GET /accounts/{id}` -> `AccountQueryService` -> `AccountViews` port.
One infrastructure adapter (`AccountProjectionAdapter`) implements both ports. The handler is idempotent
(`last_sequence_number`, strict `<`, one atomic SQL statement). Endpoints: `POST /accounts`,
`POST /accounts/{id}/deposit`, `POST /accounts/{id}/withdraw`, `GET /accounts/{id}`.
Errors (one mapping in `shared/api/ApiExceptionHandler`, body `{"error","message"}`): 400 malformed input,
404 not found, 409 concurrency conflict, 422 business rule (overdraw, non-positive amount, negative initial deposit).
Integration tests start the app on a random port against real MongoDB and PostgreSQL
(`budget.support.StoresIntegrationTest`: Testcontainers locally, CI services in CI).

## CI
`.github/workflows/ci.yml`: `build` job (package, skip tests) then `test` job (Mongo, Postgres, Kafka service containers, TCP readiness loop 30 x 5 s, then `mvn verify`). Maven repository is cached.
