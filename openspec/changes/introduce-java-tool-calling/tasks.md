# Tasks

## 1. Define the deterministic educational tool

- [ ] 1.1 Define the bounded `topic` values and versioned structured result for `getLearningFact`; implement the side-effect-free Java function and unit tests proving stable output for allowed values and rejection of missing or unknown values.

## 2. Add an isolated Tool Calling path

- [ ] 2.1 Add `POST /api/v1/chat/tool-calling` for the existing `local` and `test` profiles and register only `getLearningFact` per request; verify profile gating and that `POST /api/v1/chat` remains tool-free.
- [ ] 2.2 Add deterministic tests with a mocked `ChatModel` for a direct response and the normal tool cycle; verify the model receives only the allow-listed tool, the valid argument executes once, the structured result is sent back, and the final response is returned without requiring Ollama.

## 3. Enforce validation and the execution budget

- [ ] 3.1 Validate model-supplied arguments and the versioned tool result before execution or model follow-up; test malformed/absent arguments and invalid results to prove the Java function is not run and no invalid result is presented as trustworthy.
- [ ] 3.2 Enforce one Java tool execution per request with request-scoped state; test unknown tools, repeated calls, multi-call responses, and write requests to prove no unauthorized or second execution occurs and limit violations stop with a controlled error.

## 4. Verify the local model and reconcile the learning trail

- [ ] 4.1 Run a separate local smoke check through `POST /api/v1/chat/tool-calling` using the existing Ollama `qwen3:0.6b` configuration; verify the Java tool executes once and a non-empty final response is returned, and record the actual model, Spring AI version, and timeout without asserting exact generated prose.
- [ ] 4.2 Update `docs/local-development.md` with the tool-call sequence, deterministic CI command, local smoke procedure, endpoint/profile restrictions, and known limits; reconcile only section 2 tasks 2.1–2.5 in `introduce-agentic-profile-lookup` to match verified work, including the approved bounded-argument contract, while leaving MCP and later tasks open.
