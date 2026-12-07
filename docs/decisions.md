# Decisions

- Maven multi-module with a shared parent; common-events has no Spring dependency.
- Pinned to Spring Boot 3.5.x per the project plan.
- Generated Testcontainers config needed its PostgreSQLContainer import changed to
  org.testcontainers.containers for Boot 3.5.
- Local Qwen via Ollama prints tool calls as text instead of executing them, so OpenCode
  subagents can't run. Agent files are in place; reviews are done by pasting diffs into chat.