# Design

## Context

See `proposal.md` for the motivation and `specs/java-tool-calling/spec.md` for
the behavior contract. The existing `assistant-service` uses Java 21, Spring
Boot 3.5.10 and Spring AI 1.1.8. Its Ollama `ChatModel` is auto-configured from
external properties, and `ChatService` currently builds a synchronous request
through one `ChatClient`. `POST /api/v1/chat` is available only in the `local`
and `test` profiles, is not routed by the Gateway, and has deterministic tests
that replace `ChatModel` with a mock.

The configured model has no default in `application.yml`; local inference uses
the existing Ollama model configured by `OLLAMA_MODEL` (currently
`qwen3:0.6b`). The existing roadmap section 2 describes a no-argument tool.
For this change, the user confirmed refining that exercise to one bounded
educational argument so that argument validation is actually demonstrated.

## Goals / Non-Goals

**Goals:**

- Keep the learning path isolated from the existing 7.1 no-tool endpoint.
- Use Spring AI's managed Tool Calling cycle with a single explicitly
  allow-listed Java capability.
- Demonstrate bounded argument validation, a deterministic structured result,
  and a limit on tool execution.
- Keep CI tests independent of the local model while verifying the exact
  installed Ollama model in a separate local smoke check.

**Non-Goals:**

- No MCP, Customer or Account integration, RAG, embeddings, vector database,
  persistent conversation history, or autonomous agent.
- No change to the existing `basic-local-chat` contract or public Gateway
  routes.
- No model replacement, cloud provider, new dependency, or production-ready
  agent orchestration.

## Decisions

### Separate local/test endpoint

Add a dedicated `/api/v1/chat/tool-calling` route under the existing `local`
and `test` profiles. Keep `/api/v1/chat` on its current no-tool path. This
preserves the canonical `basic-local-chat` requirement and makes the
pedagogical transition visible rather than silently changing the 7.1 behavior.
No Gateway route is added.

### Request-scoped allow-list

Register the demonstration capability on the Tool Calling request only (for
example, with the per-request `ChatClient` tools API). Do not register it as a
default tool on the shared `ChatClient` builder or as a globally discoverable
callback. This keeps the ordinary chat path tool-free and makes the allow-list
easy to inspect.

Use one tool named `getLearningFact` with a bounded `topic` enum such as
`CHAT_CLIENT` or `TOOL_CALLING`. The implementation validates the value
explicitly and returns a fixed result record with a version marker, the topic,
and its associated fact. The method performs no I/O and changes no state.
`ToolContext`, if used to carry execution-budget state, is internal metadata
and is not part of the model-supplied argument schema.

### One tool execution, with the normal two model turns

The nominal cycle requires two model requests: the first may request the tool,
then Spring AI supplies the structured tool result for the final model
response. The limit is **one Java tool execution per user request**, not one
total model request.

Spring AI 1.1.8 manages the Tool Calling loop through its tool-calling
abstractions, but its versioned `DefaultToolCallingManager.Builder` API does
not expose the later `maxTotalToolCalls` setting. Use a request-scoped budget
guard at tool dispatch (with no shared mutable singleton counter) and abort
with a controlled error if a second execution is attempted. Do not hand-roll
the normal ChatClient tool loop. Verify the abort behavior with a mocked model
that requests a second tool call; it must not trigger another Java execution
or an unbounded model retry.

References:

- [Spring AI 1.1.8 `DefaultToolCallingManager.Builder` API](https://docs.spring.io/spring-ai/docs/1.1.8/api/org/springframework/ai/model/tool/DefaultToolCallingManager.Builder.html)
- [Ollama tool calling capability](https://docs.ollama.com/capabilities/tool-calling)

### Validate both sides of the tool boundary

Validate the enum argument before the demonstration function runs. Validate
the returned record against its expected version and allowed fields before it
is supplied back to the model. Invalid, missing, unknown, repeated, or
write-oriented tool requests must not run any additional function; return a
controlled result rather than accepting a model-invented value.

### Deterministic CI and a separate local model check

Use the existing mocked `ChatModel` pattern for automated tests. Simulate a
tool-call response followed by a final response, and assert the available tool,
the argument, the single Java execution, the structured result in the follow-up
prompt, and the final text. Also cover direct responses, invalid input,
unknown/repeated calls, and preservation of the no-tool endpoint.

Run a separate local smoke check with the existing Ollama configuration and
`qwen3:0.6b`. Verify that the Java function really executes once and that the
endpoint returns a non-empty final response; do not assert exact generated
prose. If the installed model does not make the tool call reliably, stop and
report that finding rather than silently changing the model or adding retries.

### Reconcile the existing roadmap only when implementation is verified

This change is the detailed execution of the already planned section 2, not a
new global backlog capability. During implementation completion, reconcile
tasks 2.1–2.5 in `introduce-agentic-profile-lookup`: update task 2.1 to the
approved bounded-argument contract, then mark only the matching items complete
with evidence. Leave later MCP and Customer tasks untouched. No existing task
is checked as part of this proposal.

## Risks / Trade-offs

- The small local model may select tools inconsistently → keep deterministic
  CI coverage authoritative, perform the live smoke check separately, and do
  not substitute another model without approval.
- Spring AI 1.1.8 has no documented single-call limit builder setting →
  enforce a request-scoped budget at dispatch and test the repeat-call path.
- Adding a second local endpoint increases the learning surface slightly →
  preserve the original endpoint unchanged and keep both unavailable outside
  `local`/`test`.
- Generated final wording is nondeterministic → verify tool result delivery and
  a non-empty response, not an exact sentence.

## Migration Plan

1. Add and unit-test the pure Java tool contract.
2. Add the separate local/test endpoint and request-scoped tool allow-list.
3. Add validation and the one-execution guard, then verify the cycle with a
   mocked `ChatModel`.
4. Perform the local Ollama smoke check using the existing model; keep it out of
   the automated CI suite.
5. Update the local-development guide and reconcile only the corresponding
   section 2 roadmap tasks after evidence is available.

Rollback is limited to removing the local/test route and tool registration;
the existing chat endpoint, Customer service, and Gateway remain unchanged.
