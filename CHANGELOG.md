# Changelog

All notable changes to this project are documented here.
Format: [Keep a Changelog](https://keepachangelog.com/en/1.1.0/). Versioning: [SemVer](https://semver.org/), see `docs/development.md`.

## [Unreleased]

### Added
- `DocumentStore`: SQLite upsert/read of documents and fields, keyword search, agent run log.
- `LlmClient` interface, message/tool types and `DeepSeekClient` (plain HTTP, tool calling, image input).
- SQLite connection enables foreign keys, WAL and a busy timeout.

### Changed
- Upgraded to Spring Boot 4.2.0 and Jackson 3; dependency versions verified against Maven Central (ADR 0006).

## [0.0.1] - 2026-12-06

### Added
- Repository scaffold: README, CLAUDE.md, architecture, technical, roadmap and development docs, ADRs 0001–0005.
- Maven project skeleton (Java 21, Spring Boot 3) with package layout.
- Dockerfile, docker-compose (app + optional Ollama profile), CI workflow.
- `.gitignore`, `.dockerignore`, `.editorconfig`, `.gitattributes`, `.env.example`, example eval questions.
