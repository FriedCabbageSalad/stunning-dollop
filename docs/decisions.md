# Decisions

- Maven multi-module with a shared parent; common-events has no Spring dependency.
- Pinned to Spring Boot 3.5.x per the project plan.
- Generated Testcontainers config needed its PostgreSQLContainer import changed to
  org.testcontainers.containers for Boot 3.5.
- Local Qwen via Ollama prints tool calls as text instead of executing them, so OpenCode
  subagents can't run. Agent files are in place; reviews are done by pasting diffs into chat.
- Testcontainers image tags pinned (kafka-native 3.9.1, postgres 16) because `latest` broke
  Kafka startup on CI with Testcontainers 1.x.
- Package: com.example.platform.order_service.order
- enum OrderStatus { PENDING, CONFIRMED, CANCELLED }
- record OrderItem(String productId, int quantity, BigDecimal unitPrice)
- Order.create(String customerId, List<OrderItem> items) returns a new order with status PENDING and totalAmount equal to the sum of quantity × unitPrice
- order.confirm() and order.cancel() apply the transitions
- order.getStatus() returns the current status
- Illegal transitions throw IllegalStateTransitionException (unchecked, same package) and leave the status unchanged
- API layer in order_service.api: controller -> OrderService -> OrderRepository, DTO records, ProblemDetail errors.
- springdoc-openapi 2.8.15 (the 2.x line is for Boot 3; 3.x targets Boot 4).
- JaCoCo check gate at 70% line coverage in order-service, excluding the Application class.
- Inventory uses pessimistic locking (SELECT ... FOR UPDATE) on stock rows. Optimistic locking would
  make parallel reservations of the same hot product fail and need retries; locking serialises them
  correctly with no retry logic. Stock rows are locked in productId order to avoid deadlocks.
- Reservations are unique per (order_id, product_id); duplicate events are handled on Day 8.
- Concurrency tests: 50 parallel reservations against 10 units (repeated 10x per run), plus an
  opposite-order test that proves sorted locking prevents deadlocks.
- Day 6: key Kafka messages by orderId so reserve and release for one order are processed in sequence.
- Lock timeout of 5s on pessimistic locks, so a stuck transaction cannot block the rest.
- Order events are published after commit (TransactionSynchronization), so the consumer never sees an
  event for an uncommitted order. This is a dual write, not an outbox; a crash between commit and send
  would lose the event. Accepted for this project.
- Topics are created by each producing service (3 partitions, 1 replica).
- A rejected order is cancelled locally without publishing OrderCancelled (no stock was held).
- Idempotent consumers: processed_events insert (ON CONFLICT DO NOTHING) runs in the same transaction
  as the business logic. Rejections are recorded in a second transaction because the failed reservation rolls the first back.
- Cancel-before-reserve race: inventory records cancelled orders and takes a per-order advisory lock in both handlers.
  A late OrderCreated for a cancelled order is ignored (no reply, since the order is already cancelled).
- Order service ignores replies for orders that are no longer PENDING.
- Error handling: 3 attempts, 1s apart, then <topic>.DLT. Malformed messages go straight to the DLT.
- KNOWN GAP (no outbox): events are published after the DB commit. A crash between commit and send loses
  the reply, and a redelivered OrderCreated is skipped as a duplicate, so that order can stay PENDING. Fixing
  this needs a transactional outbox or re-emitting the stored outcome for duplicates.
- Images built with Jib (eclipse-temurin:21-jre base, 3.5.1 plugin), tagged :local; no Dockerfiles.
- docker-compose: infrastructure by default, the two apps under the "apps" profile so IDE-run development still works.
- Kafka has two listeners (host: localhost:9092, containers: kafka:19092).
- CI "smoke" job: build images, compose up, wait for /actuator/health, run scripts/smoke.sh, always tear down.