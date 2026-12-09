# Roadmap: stage-wise implementation

Each stage ends at a gate I can check myself, and maps to a minor version. Claude Code works only on the stage marked **CURRENT** unless asked otherwise, and ticks items off as they are done and tested.

Effort assumes Claude Code generates the boilerplate while I write `AgentLoop` and `EvalRunner` by hand: about 7–10 days of focused work for Stages 0–3.

| Stage | Name | Version | Effort | Gate |
|---|---|---|---|---|
| 0 | Repo scaffold | 0.0.x | done | Builds in CI |
| 1 | Ask my 10 documents | 0.1.0 | 1–2 days | "send my PAN card" works on my phone; eval baseline recorded |
| 2 | Real pipeline | 0.2.0 | 2–3 days | All docs indexed; eval ≥ baseline; most files skip the paid model |
| 3 | MCP and Spring AI | 0.3.0 | 1–2 days | Same evals pass via Spring AI; Claude Desktop finds a doc via MCP |
| 4 | Measure and harden | 0.4.0+ | ongoing | Model comparison recorded; multi-step requests pass |
| — | Stable personal use | 1.0.0 | — | Running unattended on the VM for a month |

---

## Stage 0: Repo scaffold (0.0.x)

- [x] Repo structure, docs, CLAUDE.md
- [x] `.gitignore`, `.dockerignore`, `.editorconfig`, `.env.example`
- [x] Dockerfile, docker-compose.yml, CI workflow
- [x] Verify dependency versions in `pom.xml` against Maven Central (moved to Spring Boot 4.2, ADR 0006)
- [ ] First green CI build

## Stage 1: Ask my 10 documents (0.1.0) — CURRENT

Goal: a thin end-to-end slice. No local OCR, no sync job, no fallbacks yet.

**1a. Foundations**
- [x] `DocbotProperties` typed config + `application.yml`
- [x] SQLite schema `V1__init.sql` + `DocumentStore` (documents, doc_fields, agent_runs)
- [x] `LlmClient` interface + `DeepSeekClient` (chat with tools, image input); tested against a fake server, not yet the live API

**1b. Ingestion (one-shot command)**
- [x] `DriveClient`: OAuth, list folder, download file
- [x] Put 10 real documents in the Drive folder: 5 easy (PAN, payslip, digital PDFs), 5 hard (marksheet, Aadhaar photo, stamped certificate) — used an existing folder instead: 52 indexed (49 via vision, 3 local-only stubs)
- [x] `VisionExtractor`: file → `deepseek-flash` → extraction JSON (PDFs: first page via PDFBox; local-only names never sent)
- [x] `ingest` CLI command: process every file once, store results
- [x] Check all 10 rows by hand; note extraction errors — 2026-12-06: 10-doc sample looked over by owner, no errors noted (not scored per field). Voter IDs and bank docs had gone to the cloud as `other`: added `voter_id`/`bank` types, made them local-only, relabelled existing rows

**1c. Agent (written by me)**
- [x] `Tool` interface + `SearchDocsTool`, `GetDocDetailsTool` (+ `ToolRegistry`, ID masking)
- [ ] `AgentLoop` hand-written, console mode first, logs every step  ← *mine* (guide: [guides/agent-loop.md](guides/agent-loop.md); console: `ask <question>`) — Steps 1–4 done and working from the phone; Step 5 (unknown tool, tool errors, logging, `agent_runs`) next
- [x] System prompt with the rules in `docs/technical.md` (`prompts/system.txt`)

**1d. Telegram**
- [x] `TelegramHandler` long-polling + owner-ID allowlist (`TelegramBot`, `TelegramBotRunner`; tested live 2026-12-06)
- [x] `SendDocTool` (download from Drive, send to chat; tested from the phone 2026-12-10)

**1e. Evals**
- [ ] `evals/questions.json` with 10 questions (2 about documents I don't have)
- [ ] `EvalRunner` prints score + failures  ← *mine*
- [ ] Record baseline in `evals/results.md`; tag `v0.1.0`

## Stage 2: Real pipeline (0.2.0)

- [ ] `ExtractorRouter`: PDFBox for digital PDFs, OpenCV + GLM-OCR for scans
- [ ] Ollama service in compose (`--profile ocr`), model pulled
- [ ] `Validator` (PAN regex, Aadhaar Verhoeff, dates, required fields)
- [ ] Vision fallback on validation failure; respect `local-only-types`
- [ ] `needs_review` flow: bot asks me to confirm/correct on Telegram
- [ ] `DriveSyncJob` every 10 min using `modifiedTime`
- [ ] `ListDocsTool` + daily expiry-reminder message
- [ ] Deploy to Oracle VM; nightly SQLite backup to Drive
- [ ] Index every document; grow evals to 25–30 questions; compare with baseline; tag `v0.2.0`

## Stage 3: MCP and Spring AI (0.3.0)

- [ ] Port the agent to Spring AI tool calling; keep the hand-written loop in history for comparison
- [ ] Expose tools as an MCP server
- [ ] Connect Claude Desktop to it and query a document
- [ ] `LookAtDocTool` for questions the extracted fields can't answer
- [ ] Evals pass through Spring AI; tag `v0.3.0`

## Stage 4: Measure and harden (0.4.0+)

- [ ] Self-hosted Langfuse tracing (LLM + tool calls, token cost)
- [ ] Eval matrix: DeepSeek vs Gemini (score, cost, latency) in `evals/results.md`
- [ ] Multi-step requests ("renewing my passport — do I have everything valid?")
- [ ] Optional: visual retrieval (ColPali-style) vs text search, judged by evals

## Backlog / ideas

- Embeddings with `sqlite-vec` if plain search starts missing docs
- Masking pipeline: local OCR → mask IDs → cloud LLM for structuring
- Web UI is out of scope unless Telegram becomes limiting
