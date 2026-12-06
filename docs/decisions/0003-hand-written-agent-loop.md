# 0003: Hand-written agent loop before Spring AI

- Status: Accepted
- Date: 2026-12-06

## Context
The project is a learning vehicle for agents. Frameworks hide the loop that makes something an agent.

## Decision
Stages 1–2 call the LLM over plain HTTP behind an `LlmClient` interface and use a hand-written `AgentLoop`. Stage 3 ports the agent to Spring AI and compares the two.

## Consequences
- I can explain tool calling at the request/response level.
- Some extra code early on, deleted or kept for comparison in Stage 3.
- `AgentLoop` and `EvalRunner` are written by me, not generated (see CLAUDE.md).
