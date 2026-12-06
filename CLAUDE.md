# CLAUDE.md

Guidance for Claude Code when working in this repository. Read this file first, then the doc for the task at hand.

## What this project is

**DocBot** is a single-user Telegram bot that indexes my personal documents (IDs, marksheets, payslips, bills) from one Google Drive folder and lets me fetch them or ask questions about them in plain language.

It is also a **learning project**. The goal is for me (the owner) to understand and be able to explain AI pipelines, tool-calling agents, MCP and evals, not just to have a working bot. Keep that in mind in every task (see "Ground rules").

## Where things are

| Need | File |
|---|---|
| Plain overview | `README.md` |
| Components, flows, diagrams | `docs/architecture.md` |
| Stack, config, data model, tool contracts, evals | `docs/technical.md` |
| **Stage-wise implementation plan + current stage** | `docs/roadmap.md` |
| Branching, commits, versioning, releases | `docs/development.md` |
| Why key decisions were made | `docs/decisions/` (ADRs) |
| How to write `AgentLoop` (step by step) | `docs/guides/agent-loop.md` |
| Release history | `CHANGELOG.md` |

**Before starting any feature, open `docs/roadmap.md`, find the current stage (marked `CURRENT`) and work only on unchecked items in that stage** unless I ask otherwise. Tick items off (`- [x]`) when they are done and tested.

## Ground rules

1. **Do not write the learning-critical code unless I explicitly ask.** These are mine to write:
   - `agent/AgentLoop.java` (the LLM → tool → result loop)
   - `evals/EvalRunner.java` (scoring logic)

   For these, you may: explain concepts, review my code, point out bugs, write tests for them, or sketch pseudocode when I ask. Everything else (Drive auth, Telegram setup, SQLite repositories, config, Docker, boilerplate) you can generate freely.
2. **Workflow vs agent.** Ingestion is a deterministic workflow: code decides every step. Only question answering is agentic. Do not move ingestion decisions into the LLM.
3. **Keep it single-user and simple.** No user accounts, no message queues, no external DB server, no Kubernetes. SQLite is the index; Google Drive is the only copy of the documents.
4. **No frameworks that hide the agent loop in Milestones 1–2.** Plain HTTP to the LLM behind the `LlmClient` interface. Spring AI arrives in Milestone 3 (see ADR 0003).
5. **Privacy.** These are real identity documents.
   - Never log document text, full ID numbers, tokens or keys. Mask ID numbers to the last 4 digits in logs and chat replies.
   - Never commit `.env`, anything under `data/`, credentials JSON, or real document samples. Test fixtures must be synthetic.
   - Routing of sensitive doc types (Aadhaar, PAN, passport) to cloud models is controlled by config (`docbot.privacy.local-only-types`); respect it.
6. **Ask before** adding a new dependency, changing the database schema, or changing the public tool contracts in `docs/technical.md`. When you do change them, update the docs in the same commit.
7. **Verify library versions.** Versions in `pom.xml` were set without network access; check Maven Central for current stable releases when adding or upgrading dependencies.

## Commands

```bash
# build + test
mvn -B verify

# run locally (reads .env via your shell or IDE)
mvn spring-boot:run

# one-shot ingest of the Drive folder, then exit
mvn spring-boot:run -Dspring-boot.run.arguments=ingest

# ask the agent one question in the terminal (console mode)
mvn spring-boot:run "-Dspring-boot.run.arguments=ask what is my date of birth"

# run in Docker (app only)
docker compose up --build

# with local OCR (Milestone 2+)
docker compose --profile ocr up --build
docker compose exec ollama ollama pull <glm-ocr model tag>   # check the exact tag on ollama.com

# run evals (Milestone 1+)
mvn -B exec:java -Dexec.mainClass=dev.anudeep.docbot.evals.EvalRunner
```

## Code conventions

- Java 21, Spring Boot 4 (Jackson 3, `tools.jackson.*`). Package root: `dev.anudeep.docbot`.
- Packages: `config`, `drive`, `ingest`, `llm`, `store`, `agent`, `tools`, `telegram`, `evals`. One responsibility each (see `docs/architecture.md`).
- Prefer records for DTOs, constructor injection, no Lombok.
- Every tool is a class implementing `Tool` with a JSON-schema description; tool results are compact JSON strings.
- Every LLM call goes through `LlmClient`; providers are swapped by `docbot.llm.provider` config.
- Tests: JUnit 5. Mock `LlmClient` in unit tests; never call a paid API from `mvn verify`.
- Commits follow Conventional Commits (`feat:`, `fix:`, `docs:`, `chore:`, `test:`, `refactor:`). Update `CHANGELOG.md` under `[Unreleased]` for user-visible changes.

## Definition of done for any task

- Builds with `mvn -B verify`.
- Docs updated if behaviour, config, schema or tool contracts changed.
- Roadmap checkbox ticked if it completes a roadmap item.
- No secrets, real documents or unmasked ID numbers in code, logs, tests or commits.
