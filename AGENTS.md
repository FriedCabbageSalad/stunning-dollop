# Order & Inventory Platform

Java 21, Spring Boot 3, Maven multi-module,
PostgreSQL, Flyway, Kafka, JUnit 5, Testcontainers.

## Architecture

- Layers: controller -> service -> repository.
- DTOs at the API boundary.
- Never expose JPA entities through REST.
- Each service owns its own database.
- Services communicate only through Kafka events.
- Shared event contracts live in common-events.

## Database

- Schema changes only through Flyway.
- Hibernate ddl-auto must be validate.
- Use PostgreSQL for integration tests.
- Never use H2.

## Testing

- Unit tests for domain logic.
- WebMvcTest for REST controllers.
- DataJpaTest for persistence.
- Testcontainers for integration tests.
- Awaitility for asynchronous Kafka tests.
- Never use Thread.sleep in asynchronous tests.
- Test concurrent inventory reservations.

## Coding Rules

- Follow existing conventions.
- Keep changes minimal.
- Avoid unnecessary abstractions.
- Never weaken an assertion to make a test pass.
- Do not modify unrelated modules.

## Definition of Done

- mvn verify passes.
- New behaviour has tests.
- Existing tests remain green.
- docs/decisions.md is updated.
- No unrelated changes are introduced.