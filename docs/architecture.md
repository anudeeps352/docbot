# Architecture

DocBot is **one Spring Boot process** with two halves that share a SQLite index:

- an **ingestion workflow** that turns files in a Google Drive folder into structured records (code decides every step), and
- a **query agent** that answers Telegram messages by letting an LLM choose which tools to call (the LLM decides the steps).

Google Drive holds the only copy of every document. SQLite holds only what was extracted from them.

## System context

```mermaid
flowchart LR
    me([Me on Telegram]) <-->|messages, files| bot
    drive[(Google Drive\n/Documents/Bot)] -->|new / changed files| bot
    bot -->|send_doc downloads| drive
    subgraph host[Oracle free VM]
        bot[DocBot service]
        ollama[Ollama\nGLM-OCR]
        db[(SQLite\ndocbot.db)]
        bot --> db
        bot --> ollama
    end
    bot -->|API calls| llm[LLM APIs\ndeepseek-flash / Gemini]
    claude([Claude Desktop]) -.->|MCP, Milestone 3| bot
```

## Components

```mermaid
flowchart TB
    subgraph agent[Query agent - LLM decides]
        tg[Telegram handler] --> loop[AgentLoop]
        loop <--> tools[Tools]
    end
    subgraph ingest[Ingestion workflow - code decides]
        sync[DriveSyncJob] --> extract[Extractor router]
        extract --> validate[Validator]
    end
    tools --> store[(DocumentStore - SQLite)]
    validate --> store
    loop --> llmc[LlmClient]
    extract --> llmc
    tools --> drivec[DriveClient]
    sync --> drivec
```

| Package | Component | Responsibility |
|---|---|---|
| `telegram` | `TelegramHandler` | Long-polls Telegram, drops messages from anyone but the owner's user ID, hands text to the agent, sends replies/files |
| `agent` | `AgentLoop` | Sends conversation + tool definitions to the LLM, executes requested tools, loops until a final answer or `MAX_STEPS` |
| `tools` | `SearchDocsTool`, `GetDocDetailsTool`, `SendDocTool`, … | Thin wrappers over `DocumentStore` and `DriveClient`; each returns compact JSON |
| `drive` | `DriveClient`, `DriveSyncJob` | Drive API access; scheduled detection of new/changed files by `modifiedTime` |
| `ingest` | `ExtractorRouter`, `PdfTextExtractor`, `LocalOcrExtractor`, `VisionExtractor`, `Validator` | Turns one file into a validated `ExtractionResult` |
| `llm` | `LlmClient` + provider implementations | One interface for chat, tool calling and image input; provider chosen by config |
| `store` | `DocumentStore` | SQLite access: documents, fields, agent run logs |
| `evals` | `EvalRunner` | Runs `evals/questions.json` against the agent and prints a score |
| `config` | `DocbotProperties` | Typed configuration (`docbot.*`) |

## Ingestion flow (Milestone 2 target)

Milestone 1 sends every file straight to the vision model. Milestone 2 introduces routing so free local steps handle most files.

```mermaid
flowchart LR
    f[New file] --> t{Text layer?}
    t -- yes --> pdf[PDFBox]
    t -- no, scan --> cv[OpenCV deskew/crop] --> ocr[GLM-OCR local]
    pdf --> llm[LLM: text to JSON]
    ocr --> llm
    llm --> v{Fields valid?}
    v -- yes --> s[(Store, confidence=high)]
    v -- no --> vis[Vision fallback\ndeepseek-flash on image]
    vis --> v2{Valid now?}
    v2 -- yes --> s
    v2 -- no --> ask[Ask owner on Telegram]
    ask -->|confirmed / corrected| s
```

Sensitive document types listed in `docbot.privacy.local-only-types` never take the vision-fallback branch; they go straight to the owner for confirmation instead.

## Query flow

```mermaid
sequenceDiagram
    participant Me
    participant TG as TelegramHandler
    participant A as AgentLoop
    participant L as LlmClient
    participant T as Tools
    Me->>TG: "Is anything expiring in 6 months?"
    TG->>A: question
    loop until final answer (max 6 steps)
        A->>L: messages + tool definitions
        L-->>A: tool call(s) or final text
        A->>T: run tool(s)
        T-->>A: JSON result
    end
    A-->>TG: answer (+ files to send)
    TG-->>Me: reply
```

## Design principles

1. **Workflow where it can be, agent where it must be.** Ingestion is predictable code; only open-ended questions are agentic. ([ADR 0001](decisions/0001-workflow-vs-agent.md))
2. **Drive is the source of truth.** The index can always be rebuilt from Drive. ([ADR 0002](decisions/0002-sqlite-and-drive.md))
3. **Learn the loop before the framework.** Hand-written agent loop first, Spring AI later. ([ADR 0003](decisions/0003-hand-written-agent-loop.md))
4. **No inbound network.** Telegram long-polling, so the VM exposes nothing but SSH. ([ADR 0004](decisions/0004-telegram-long-polling.md))
5. **Cheap first, paid on failure.** Local extraction first, cloud vision only when validation fails. ([ADR 0005](decisions/0005-extraction-routing.md))

## Deployment view

- Single host: Oracle Cloud Always Free Ampere A1 (ARM64). Check current free-tier limits at sign-up.
- `docker compose` runs `docbot` and, from Milestone 2, `ollama` (profile `ocr`).
- Volume `./data` holds `docbot.db`; a nightly job copies it to Drive.
- Secrets come from `.env` (never committed).
