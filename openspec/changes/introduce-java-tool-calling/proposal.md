# Proposal

## Why

After the completed Spring AI ChatClient foundation (7.1), the next learning step is to observe a complete Tool Calling cycle before adding MCP or business data. The existing roadmap already identifies this exercise as section 2; this change gives that planned milestone its own verifiable specification and implementation sequence without adding another global backlog item.

## What Changes

- Add one deterministic, non-business Java tool with a single bounded educational argument and a fixed, versioned structured result.
- Expose the demonstration through a separate `POST /api/v1/chat/tool-calling` endpoint restricted to the existing `local` and `test` profiles. Preserve the existing no-tool `POST /api/v1/chat` contract.
- Register only the demonstration tool for this flow, validate its argument and result, and limit execution to one tool invocation before a final model response.
- Use the existing Ollama model for a local end-to-end smoke check, while keeping automated tests deterministic and independent of Ollama.
- Keep the learning scope limited to Spring AI Tool Calling; do not introduce MCP, Customer or Account access, RAG, embeddings, vector storage, persistent conversation memory, or autonomous-agent behavior.

## Capabilities

### New Capabilities

- `java-tool-calling`: controlled local/test Tool Calling with one allow-listed Java demonstration tool, bounded input, and a validated structured result.

### Modified Capabilities

None. The existing `basic-local-chat` capability remains unchanged; its endpoint continues to expose no tools.

## Impact

- `assistant-service`: local/test-only endpoint and the minimal service/tool wiring needed for the demonstration.
- Automated tests: mocked `ChatModel` tests for selection, tool execution, validation, call limits, result handling, and final response; no live Ollama dependency in CI.
- Local development documentation: explain the two model turns around one tool invocation and provide a separate Ollama smoke-check procedure.
- No expected dependency or database changes: reuse the existing Spring AI 1.1.8 and Ollama integration.
