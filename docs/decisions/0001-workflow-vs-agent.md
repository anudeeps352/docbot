# 0001: Ingestion is a workflow, question answering is an agent

- Status: Accepted
- Date: 2026-12-06

## Context
Both ingestion and question answering use an LLM. Letting the LLM drive every step is flexible but less predictable, harder to test and more expensive.

## Decision
Ingestion is a deterministic workflow: code routes each file (PDF text, OCR, vision fallback, validation, human confirmation). Only question answering is agentic: the LLM chooses which tools to call in a loop.

## Consequences
- Ingestion is testable with fixtures and costs little.
- The agent handles open-ended questions without hardcoded intent parsing.
- New ingestion behaviour means new code, not a prompt change.
