# Changelog

All notable changes to this project are documented here.
Format: [Keep a Changelog](https://keepachangelog.com/en/1.1.0/). Versioning: [SemVer](https://semver.org/), see `docs/development.md`.

## [Unreleased]

### Added
- Hand-written `AgentLoop`: tool-calling loop (max 6 steps) answering questions and sending documents over Telegram.
- Console mode: `ask <question>` runs the agent once in the terminal.
- Telegram bot (long polling, owner-only) and the `send_doc` tool; `Agent` interface for the agent loop to implement.
- Agent tools `search_docs` and `get_doc_details` with ID masking, a tool registry and the system prompt.
- `ingest` command: one-shot Drive folder → vision extraction → SQLite, skipping unchanged files.
- `DriveClient` (read-only OAuth installed-app flow), `VisionExtractor`, PDF first-page rendering (PDFBox).
- Stage 1 privacy guard: files named like a local-only type (PAN, Aadhaar, passport) are stored as stubs and never sent to a cloud model.
- `DocumentStore`: SQLite upsert/read of documents and fields, keyword search, agent run log.
- `LlmClient` interface, message/tool types and `DeepSeekClient` (plain HTTP, tool calling, image input).
- SQLite connection enables foreign keys, WAL and a busy timeout.

### Changed
- Tests never read `.env` (`DOCBOT_ENV_FILE`).
- New doc types `voter_id` and `bank`; both are local-only by default and caught by the file-name rule.
- Local runs read settings from `.env` in the project folder.
- Docker entrypoint passes arguments through (`docker compose run --rm docbot ingest`).
- Upgraded to Spring Boot 4.2.0 and Jackson 3; dependency versions verified against Maven Central (ADR 0006).

## [0.0.1] - 2026-12-06

### Added
- Repository scaffold: README, CLAUDE.md, architecture, technical, roadmap and development docs, ADRs 0001–0005.
- Maven project skeleton (Java 21, Spring Boot 3) with package layout.
- Dockerfile, docker-compose (app + optional Ollama profile), CI workflow.
- `.gitignore`, `.dockerignore`, `.editorconfig`, `.gitattributes`, `.env.example`, example eval questions.
