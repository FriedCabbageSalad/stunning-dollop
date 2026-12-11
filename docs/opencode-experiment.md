# OpenCode experiment log

Setup: Ollama + qwen3:8b (4k context copy), RTX 4050 6GB laptop. One task per session,
results checked by hand and by running the tests.

| Task | Attempts | Result | What went wrong |
|---|---|---|---|
| 1. State machine test | 2 | Completed after a second prompt to fix the issue | Missing `Arguments` import; passed a `double` to `isEqualByComparingTo` |
| 2. WebMvcTest | 1, then replaced by hand | Not usable; rewritten manually | 16+ min to generate. Wrong package for imports; non-existent `is404()`/`is409()`; `String` passed for a `UUID`; `patch` instead of `post`; 404 test never stubbed the exception; weakened 400 asserts to `is4xxClientError()`; `"price"` instead of `"unitPrice"`; unclosed string; missing semicolon |
| 3. Optimistic-lock test | not attempted with OpenCode | Written by hand | Chosen by hand after Tasks 1-2: Hibernate/Spring details too risky for 8B on this hardware |
| 4. Full-flow @SpringBootTest | not attempted with OpenCode | Written by hand | Same reason |


## Error patterns in generated code

- **Syntax slips in long string literals.** Hand-escaped JSON (`\"customerId\"...`) produced an
  unclosed string and a missing semicolon. Text blocks (`"""`) avoid the escaping.
- **Plausible but wrong names.** The model used `price` where the spec's record field is `unitPrice`.
  This compiles and runs, and fails quietly, so tests must be read, not just run.
- **Imports and types.** Missing `Arguments` import; `double` passed where AssertJ needs a
  `String` or `BigDecimal`.
- **Dropped requirements.** The model left out the `jsonPath("$.status")` assertion from the spec
  in the valid-create test.
- **Unused code.** An unused `id` variable was left in a test.
- **Cost.** 16+ minutes for one file on a 6GB GPU with part of the model on CPU.
- **Weakened assertions.** Exact status checks (400) became `is4xxClientError()`, despite the
  prompt saying never to weaken assertions.
- **Tests that pass for the wrong reason.** A 404 test without a stubbed exception would hit a
  `null` and return 500; a `patch` against a `post` endpoint returns 405.
- **Invented API.** `status().is404()` and `is409()` do not exist in Spring's test matchers.

Takeaway: every generated test needs a read-through against the spec before it is trusted.

## Other findings

- Qwen2.5-Coder 7B and 14B printed tool calls as text instead of running them.
  Qwen3 8B calls tools correctly.
- Subagent delegation (`@test-writer`, `@reviewer`) was not tried with Qwen3.
- 37% of the Qwen3 8B model ran on CPU at 8k context (6.6 GB), which was the main cause of slowness.

## Reviewer pass: ReservationService (Day 5)

| Finding | Real? | Notes |
|---|---|---|
| "No finding" | Missed known gaps | Did not mention: reserve/release racing on the same order; the same order reserved twice in parallel (unique-constraint violation escapes as a raw DataIntegrityViolationException); no lock timeout |

Takeaway: an open-ended "find races" prompt let a small model answer "none". A reviewer pass from this model
is not evidence that code is correct.

## Reviewer retry (narrow question)

Asked directly about the duplicate-reservation race, the model identified the unique-constraint failure
and that it is unhandled. It named the wrong exception (SQLIntegrityConstraintViolationException instead of
Spring's DataIntegrityViolationException), claimed the uniqueness guarantee was violated (it is the
constraint that fires, so the guarantee holds), and rated it BLOCKER (SHOULD FIX is closer).
Takeaway: a precise question gets a mostly useful answer from the 8B model; an open-ended review
gets "no finding". Verify exception names and severities against the code.