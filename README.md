# Order & Inventory Platform

Two Spring Boot services that coordinate through Kafka events. An order service accepts orders, an inventory service reserves stock, and the order is confirmed or cancelled depending on the outcome. The project was built in ten days with CI protecting `main`, tests running against real PostgreSQL and Kafka containers, and locally hosted AI coding agents (OpenCode + Ollama) for part of the work.

**Stack:** Java 21, Spring Boot 3.5, Maven multi-module, PostgreSQL 16, Flyway, Apache Kafka, JUnit 5, Mockito, Testcontainers, Awaitility, JaCoCo, Docker Compose, Jib, GitHub Actions.

## Architecture

The services never call each other directly. They only exchange events (choreography).

```mermaid
sequenceDiagram
    participant C as Client
    participant O as order-service
    participant K as Kafka
    participant I as inventory-service

    C->>O: POST /orders
    O->>O: save order as PENDING
    O->>K: orders.created (after commit)
    K->>I: orders.created
    alt stock available
        I->>I: reserve stock (row locks)
        I->>K: inventory.reserved
        K->>O: inventory.reserved
        O->>O: order CONFIRMED
    else insufficient stock or unknown product
        I->>K: inventory.rejected
        K->>O: inventory.rejected
        O->>O: order CANCELLED
    end
    C->>O: POST /orders/{id}/cancel
    O->>K: orders.cancelled
    K->>I: orders.cancelled
    I->>I: release reservation
```

Order status transitions:

```mermaid
stateDiagram-v2
    [*] --> PENDING
    PENDING --> CONFIRMED: stock reserved
    PENDING --> CANCELLED: stock rejected or customer cancels
    CONFIRMED --> CANCELLED: customer cancels
```

| Module | Purpose |
|---|---|
| `common-events` | Event records and topic names shared by both services (no Spring dependency) |
| `order-service` (port 8080) | Orders API, order state machine, publishes `orders.*`, consumes `inventory.*` |
| `inventory-service` (port 8081) | Stock API, reservations, consumes `orders.*`, publishes `inventory.*` |

Each service owns its own database. Schema changes happen only through Flyway migrations, and Hibernate runs with `ddl-auto=validate`.

## Run it locally

Prerequisites: Java 21, Maven, Docker Desktop. On Windows, use Git Bash for the shell scripts.

```bash
bash scripts/run-local.sh
```

This builds both service images with Jib (no Dockerfiles), starts both databases, Kafka and the two services with Docker Compose, and waits for their health endpoints.

Then:

- Order API docs: http://localhost:8080/swagger-ui.html
- Inventory API docs: http://localhost:8081/swagger-ui.html
- End-to-end check: `bash scripts/smoke.sh`
- Stop everything: `docker compose --profile apps down -v`

To run the services from an IDE instead, start only the infrastructure with `docker compose up -d`, then run `mvn -pl inventory-service spring-boot:run` and `mvn -pl order-service spring-boot:run` in two terminals. Kafka has two listeners: `localhost:9092` for tools on the host and `kafka:19092` for containers.

### API in brief

| Method | Path | Service |
|---|---|---|
| POST | `/orders` | order |
| GET | `/orders/{id}` | order |
| POST | `/orders/{id}/cancel` | order |
| PUT | `/stock/{productId}` | inventory |
| GET | `/stock/{productId}` | inventory |

Errors are returned as RFC 7807 `application/problem+json`: 400 for validation, 404 for unknown ids, 409 for illegal state changes or insufficient stock.

## Tests

Docker must be running, because the integration tests start real PostgreSQL and Kafka containers.

```bash
mvn -B clean verify
```

What is covered:

- Unit tests for the order state machine and stock arithmetic.
- `@WebMvcTest` for the REST contract and error responses.
- `@DataJpaTest` on Testcontainers PostgreSQL, including an optimistic-lock conflict.
- A concurrency test: 50 parallel reservations against 10 units (repeated 10 times), and an opposite-lock-order test that proves there are no deadlocks.
- Kafka integration tests with Awaitility (no `Thread.sleep`) that check topics, payloads and message keys.
- Idempotency tests: duplicate events, redelivered rejections, cancel-before-reserve, and a malformed message that ends up on the dead-letter topic while later messages still process.
- A JaCoCo gate that fails the `order-service` build below 70% line coverage.

### CI

`.github/workflows/ci.yml` runs on every pull request and on pushes to `main`:

1. **build**: `mvn -B verify` (all tests and the coverage gate).
2. **smoke** (after build): builds the images, starts the full stack with Docker Compose, waits for the health endpoints, runs `scripts/smoke.sh`, and always tears the stack down.

`main` is protected: a pull request can only merge when both checks pass.

## Design decisions

The full log is in [`docs/decisions.md`](docs/decisions.md). The main points:

**Choreography instead of orchestration.** There are only two services and a linear flow, so a central coordinator would add a third moving part for little benefit. Each service reacts to events and owns its part of the saga. The trade-off is that the overall flow is only visible by reading both services, and events on different topics have no ordering relationship (see cancel-before-reserve below).

**Pessimistic locking for stock.** Reserving stock takes `SELECT ... FOR UPDATE` on the stock rows. Optimistic locking would make parallel reservations of a popular product fail and need retry logic; locking simply serialises them. Rows are locked in sorted product order so two orders that list the same products in different orders cannot deadlock, and a lock timeout stops one stuck transaction from blocking the rest.

**Idempotent consumers.** Kafka delivers at least once, so every handler records the event id in a `processed_events` table with `INSERT ... ON CONFLICT DO NOTHING`, in the same transaction as the business change. A repeat is skipped, and a crash cannot leave the record and the change out of sync. A rejected reservation is recorded in a second transaction, so a redelivery cannot be re-evaluated against new stock levels.

**Cancel-before-reserve.** `orders.created` and `orders.cancelled` are different topics, so a cancel can overtake the reservation it belongs to. Inventory records cancelled orders and takes a per-order advisory lock in both handlers, so a late `OrderCreated` for an already-cancelled order is ignored.

**Failure handling.** Failed messages are retried 3 times, 1 second apart, then published to `<topic>.DLT`. Malformed messages go straight there so they cannot block a partition.

**Why Kafka.** Events are kept in a durable log and can be replayed, consumers are decoupled from producers, and keying messages by order id keeps one order's events in sequence within a topic. The cost is operating a broker and handling at-least-once delivery, which is why the idempotency work above exists.

**Known limitation: no outbox.** Events are published after the database commit. A crash between the commit and the send would lose the event, and because a redelivered `OrderCreated` is skipped as a duplicate, that order could stay `PENDING`. A transactional outbox would close the gap and is the first stretch goal.

## How I used local AI agents

Setup: OpenCode with Ollama, on a laptop with 16 GB RAM and an RTX 4050 (6 GB VRAM). Details and per-task results are in [`docs/experiments.md`](docs/experiments.md).

### The three roles

The agent definitions are in `.opencode/agents/`, and `AGENTS.md` holds the shared project rules.

- **test-writer**: writes tests from a specification, never touches production code, never weakens an assertion.
- **implementer**: writes code to make existing tests pass, keeps changes minimal, runs `mvn verify`.
- **reviewer**: read-only; reviews a diff against `AGENTS.md` and classifies findings as BLOCKER, SHOULD FIX or NIT.

My own role was to write the specification, decide the design (locking, event contracts, transaction boundaries), and review every diff. The agents never decided architecture.

### What the reviewer caught

An open-ended review request ("find races the tests do not cover") returned "no finding", even though gaps existed. A narrow question about the same-order-reserved-twice case got a mostly right answer: it found that the second call fails on the unique constraint and that nothing handles it. It also named the wrong exception type (a generic JDBC one instead of Spring's `DataIntegrityViolationException`), claimed the uniqueness guarantee was violated (the constraint fired, so it held), and overstated the severity. That finding led to a test that pins the behaviour, and later to the idempotency work.

The lesson: a small reviewer model works when you ask one precise question, and it cannot be treated as evidence that code is correct.

### Where Qwen got something wrong

- **Qwen2.5-Coder (7B and 14B)** printed tool calls as plain text instead of executing them, so no file was ever written. Qwen3 8B called tools correctly.
- **Compile errors in the first generated test**: a missing `Arguments` import, and a `double` passed to an AssertJ method that wants a `String` or `BigDecimal`.
- **The controller test was not usable**: wrong package for imports, non-existent `is404()` / `is409()` matchers, a `String` passed where a `UUID` was needed, `patch` against a `POST` endpoint, a 404 test that never stubbed the exception, hand-escaped JSON with an unclosed string and a missing semicolon, and the wrong field name (`price` instead of `unitPrice`) that would have compiled and failed quietly.
- **Weakened assertions**: exact status checks (400) became `is4xxClientError()`, despite a rule against it.
- **Speed**: a single five-case prompt took over 16 minutes and hit the client timeout.

### What changed in AGENTS.md as a result

<!-- Fill in after updating AGENTS.md. Suggested additions, based on the failures above:
- Build JSON request bodies in tests with Java text blocks, not escaped strings.
- Use the exact field names from the DTO records.
- Assert exact HTTP status codes (isBadRequest, isNotFound, isConflict), never ranges.
- Import every class you use; do not invent methods.
- One prompt, one file. -->

### Local inference compared with a cloud coding model

<!-- Edit to match your experience. Points from this project:
- The local 8B model produced single small files slowly, and every output needed a read-through.
- A cloud model wrote most of the larger pieces (locking, idempotency, error handling) and was faster, but also made mistakes that the compiler or tests caught: a wrong import package, and Kafka client settings that ignored the Testcontainers broker.
- Local: no cost, no code leaves the machine, works offline. Cloud: faster, better at multi-file design, still needs review. -->

### Start OpenCode and Ollama

```bash
ollama pull qwen3:8b
```

Create a smaller-context copy so the model fits in 6 GB of VRAM (put this in a file called `Modelfile`):

```
FROM qwen3:8b
PARAMETER num_ctx 4096
```

```bash
ollama create qwen3:8b-4k -f Modelfile
ollama ps          # PROCESSOR should read 100% GPU
```

Point OpenCode at it in `~/.config/opencode/opencode.json`:

```json
{
  "$schema": "https://opencode.ai/config.json",
  "provider": {
    "ollama": {
      "npm": "@ai-sdk/openai-compatible",
      "name": "Ollama",
      "options": {
        "baseURL": "http://localhost:11434/v1",
        "timeout": 1800000,
        "chunkTimeout": 1800000
      },
      "models": {
        "qwen3:8b-4k": { "name": "Qwen3 8B 4k", "tools": true }
      }
    }
  },
  "model": "ollama/qwen3:8b-4k"
}
```

Then run `opencode` from the repository root. Tab switches between Plan (read-only) and Build mode. Adding `/no_think` to a prompt skips Qwen3's long reasoning phase. Give it one small task per session, and check `git status` afterwards to confirm what was actually written.

## Repository layout

```
common-events/        shared event records and topic names
order-service/        orders API, state machine, Kafka producer/consumer
inventory-service/    stock API, reservations, Kafka producer/consumer
scripts/              run-local.sh, smoke.sh, wait-for-health.sh
docs/                 decisions.md, experiments.md
.opencode/agents/     test-writer, implementer, reviewer
.github/workflows/    CI (build + smoke)
docker-compose.yml    databases, Kafka, and (profile "apps") both services
AGENTS.md             rules shared by all agents
```