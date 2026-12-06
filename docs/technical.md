# Technical documentation

## Stack

| Layer | Choice | Notes |
|---|---|---|
| Language / runtime | Java 21 | Records, virtual threads available |
| Framework | Spring Boot 4.2 | Scheduling, config, DI; Jackson 3 (`tools.jackson`). See ADR 0006 |
| LLM access | Plain HTTP behind `LlmClient` (M1–M2), Spring AI (M3) | OpenAI-compatible request format |
| Vision + agent model | `deepseek-flash` | Only DeepSeek model that accepts images (JPEG/PNG/GIF/WebP, not PDF); at most 1024 tokens per image; thinking mode disabled per request |
| Comparison model | Gemini free tier | Evals only; free-tier inputs may be used for training, so no real documents |
| Local OCR | GLM-OCR via Ollama | Milestone 2; ARM-friendly |
| PDF text | Apache PDFBox | Digital PDFs skip OCR entirely |
| Image prep | OpenCV | Deskew/crop phone photos |
| Storage | Google Drive API v3 | One folder, OAuth on the owner's account |
| Index | SQLite via `sqlite-jdbc` | Single file in `data/` |
| Bot | TelegramBots library, long-polling | No webhook, no open ports |
| Tracing | Structured logs (M1), Langfuse self-hosted (M4) | |
| Build / CI | Maven, GitHub Actions | |
| Packaging | Docker (multi-arch base images), docker compose | |

Dependency versions in `pom.xml` were checked against Maven Central on 2026-12-06. Prefer versions managed by the Spring Boot BOM; check Maven Central for anything it does not manage.

## Project layout

```
docbot/
├── CLAUDE.md                 # instructions for Claude Code
├── README.md
├── CHANGELOG.md
├── pom.xml
├── Dockerfile
├── docker-compose.yml
├── .env.example
├── data/                     # SQLite db + local state (gitignored)
├── evals/
│   └── questions.example.json
├── docs/
│   ├── architecture.md
│   ├── technical.md
│   ├── roadmap.md
│   ├── development.md
│   └── decisions/            # ADRs
└── src/
    ├── main/java/dev/anudeep/docbot/
    │   ├── DocbotApplication.java
    │   ├── config/  drive/  ingest/  llm/
    │   ├── store/   agent/  tools/   telegram/  evals/
    └── main/resources/application.yml
```

## Configuration

All settings live under `docbot.*` in `application.yml` and are overridden by environment variables or, for local runs, by a `.env` file in the project folder (imported via `spring.config.import`; use relative paths there, e.g. `secrets/credentials.json`) (Spring relaxed binding: `docbot.llm.api-key` ← `DOCBOT_LLM_API_KEY`).

| Env var | Required | Purpose |
|---|---|---|
| `TELEGRAM_BOT_TOKEN` | yes | From BotFather |
| `TELEGRAM_OWNER_ID` | yes | Numeric Telegram user ID; all other senders are ignored |
| `DOCBOT_ENV_FILE` | no | Local settings file to import, default `.env`. Tests point it at a missing file so they never see real keys |
| `DOCBOT_LLM_PROVIDER` | yes | `deepseek` \| `gemini` \| `anthropic` \| `ollama` |
| `DOCBOT_LLM_API_KEY` | yes (cloud) | Key for the chosen provider |
| `DOCBOT_LLM_BASE_URL` | no | e.g. `https://api.deepseek.com` |
| `DOCBOT_LLM_MODEL` | yes | e.g. `deepseek-flash` |
| `GOOGLE_DRIVE_FOLDER_ID` | yes | ID of `/Documents/Bot` |
| `GOOGLE_CREDENTIALS_PATH` | yes | Path to OAuth client JSON (mounted, gitignored) |
| `GOOGLE_TOKENS_DIR` | yes | Where the OAuth refresh token is stored (`data/tokens`) |
| `DOCBOT_DB_PATH` | no | Default `data/docbot.db` |
| `OLLAMA_BASE_URL` | M2 | Default `http://ollama:11434` in compose |
| `DOCBOT_OCR_MODEL` | M2 | GLM-OCR model tag in Ollama |
| `DOCBOT_PRIVACY_LOCAL_ONLY_TYPES` | no | Comma list; default `aadhaar,pan,passport,voter_id,bank` |

## Data model

```sql
CREATE TABLE documents (
  id             INTEGER PRIMARY KEY,
  drive_file_id  TEXT UNIQUE NOT NULL,
  file_name      TEXT NOT NULL,
  mime_type      TEXT,
  drive_modified TEXT,                 -- skip re-processing if unchanged
  doc_type       TEXT,                 -- pan | aadhaar | passport | voter_id | bank | marksheet | payslip | bill | certificate | other
  title          TEXT,
  summary        TEXT,
  full_text      TEXT,
  extractor      TEXT,                 -- pdfbox | glm-ocr | vision:<model> | filename | manual
  confidence     TEXT,                 -- high | low | needs_review; null = not validated (Stage 1)
  created_at     TEXT DEFAULT CURRENT_TIMESTAMP,
  updated_at     TEXT
);

CREATE TABLE doc_fields (
  doc_id  INTEGER REFERENCES documents(id) ON DELETE CASCADE,
  name    TEXT,                        -- holder_name, doc_number, issue_date, expiry_date, ...
  value   TEXT,
  valid   INTEGER,                     -- 1 = passed validation
  PRIMARY KEY (doc_id, name)
);

CREATE TABLE agent_runs (
  id          INTEGER PRIMARY KEY,
  question    TEXT,
  steps_json  TEXT,                    -- LLM turns + tool calls (no document text, masked IDs)
  answer      TEXT,
  model       TEXT,
  tokens_in   INTEGER,
  tokens_out  INTEGER,
  created_at  TEXT DEFAULT CURRENT_TIMESTAMP
);
```

Schema changes go through numbered migration scripts in `src/main/resources/db/` (`V1__init.sql`, …) applied at startup.

## Extraction contract

Every extractor returns the same JSON, validated before storage:

```json
{
  "doc_type": "passport",
  "title": "Indian passport",
  "holder_name": "…",
  "doc_number": "…",
  "issue_date": "2021-03-15",
  "expiry_date": "2031-03-14",
  "summary": "Indian passport issued 2021, valid until 2031.",
  "other_fields": { "place_of_issue": "…" }
}
```

Dates are ISO-8601 or `null`. A response that does not parse is a failed extraction. `summary` must not contain ID numbers (it is returned unmasked by `search_docs`). An unknown `doc_type` is stored as `other`. Core fields and `other_fields` are stored as rows in `doc_fields`.

## Ingestion (Stage 1)

`Ingester` processes each file in the Drive folder:

1. `modifiedTime` unchanged since the last run → skip.
2. Not JPEG/PNG/GIF/WebP/PDF (e.g. HEIC, Google Docs) → skip.
3. **File name suggests a type in `local-only-types`** (`LocalOnlyNameRule`: e.g. `PAN`, `pancard`, `aadhaar`/`aadhar`, `passport`, `voter`/`EPIC`/`elector`, `bank`/`passbook`/`cheque`/bank names) → store a stub row (`doc_type` from the name, `extractor = filename`, `confidence = needs_review`, no fields). The file is never downloaded or sent to a cloud model. Stage 2's local OCR fills in the fields.
4. Otherwise download → PDFs: first page rendered to PNG at 150 DPI (PDFBox) → `deepseek-flash` vision call → store document and fields.

The rule only sees names, so **name sensitive files clearly**. If the model reports a local-only type for a file the rule didn't catch, a warning is logged naming the Drive file id. One failing file does not stop the run. Password-protected PDFs fail with a clear message. Logs carry Drive file ids, never file names or contents.


**Validation rules**

- PAN: `^[A-Z]{5}[0-9]{4}[A-Z]$`
- Aadhaar: 12 digits, Verhoeff checksum
- Dates parse; `expiry_date` > `issue_date`
- Required fields per `doc_type` present

## LlmClient

```java
public interface LlmClient {
    LlmResponse chat(List<Message> messages, List<ToolSpec> tools);   // tool calling
    String extract(byte[] image, String mimeType, String prompt);    // vision -> JSON text
    String model();                                                  // for logs and agent_runs
}
```

Types (`dev.anudeep.docbot.llm`): `Message` (role + content, or assistant `toolCalls`, or tool result with `toolCallId`), `ToolCall(id, name, argumentsJson)`, `ToolSpec(name, description, parametersSchema)`, `LlmResponse(content, toolCalls, finishReason, usage)`. `DeepSeekClient` posts to `{base-url}/chat/completions` (OpenAI-compatible) and sends `"thinking": {"type": "disabled"}`. `extract` accepts JPEG/PNG/GIF/WebP only; PDFs must be rendered to images first.

Implementations: `DeepSeekClient` (M1), `GeminiClient` (evals), `OllamaClient` (M2), Spring AI adapter (M3). Selected by `docbot.llm.provider`.

## Tool contracts

| Tool | Arguments | Returns | Stage |
|---|---|---|---|
| `search_docs` | `query: string`, `doc_type?: string` | Up to 5 `{id, title, doc_type, summary}` | M1 |
| `get_doc_details` | `doc_id: int` | `{id, title, doc_type, fields{name: {value, valid}}, confidence}` | M1 |
| `send_doc` | `doc_id: int` | `{sent: true, file_name}`; file goes to the owner's chat | M1 |
| `list_docs` | `doc_type?: string`, `expiring_before?: date` | Matching docs sorted by date | M2 |
| `look_at_doc` | `doc_id: int`, `question: string` | Vision model's answer about the original image | M3 |

ID numbers in tool results are masked to the last 4 characters unless the tool is `send_doc` (`ABCDE1234F` → `XXXXXX234F`). `doc_number` is always masked; other values, titles and summaries have PAN-shaped strings and runs of 8+ digits masked (`Masking`). Dates and amounts are left alone.

Conventions (`dev.anudeep.docbot.tools`): every tool implements `Tool` (name, description, JSON-Schema parameters, `execute(argumentsJson) → JSON string`). Results are compact JSON with null values left out. `search_docs` returns a JSON array (`[]` when nothing matches). Bad arguments return `{"error": "..."}` so the model can correct itself. `ToolRegistry` only looks tools up by name; handling unknown tools and exceptions is the agent loop's job.

The system prompt lives in `src/main/resources/prompts/system.txt` (`{today}` is filled in by `SystemPrompt`).

## Telegram (Stage 1)

`TelegramBotRunner` starts long polling after startup (not for `ingest`, and not when the token or owner id is missing). `TelegramBot` answers only messages from `TELEGRAM_OWNER_ID`; other senders get no reply. `/start` and `/help` show a short help text; any other text goes to the `Agent` bean (`agent.Agent`, implemented by `AgentLoop`) and the answer is sent back, split at Telegram's 4096-character limit. Until an `Agent` bean exists, the bot replies that the agent isn't written yet. `send_doc` downloads the file from Drive and sends it to the owner's chat through `OwnerChat`; the file never passes through the model. Message text is never logged.

## Agent loop rules

- `MAX_STEPS = 6`; return a fallback message if exceeded.
- System prompt: answer only from tool results; say "not indexed" when nothing matches; name the source document; never reveal full ID numbers.
- Every run is written to `agent_runs`.

## Evals

`evals/questions.json` (gitignored, contains real answers) follows `evals/questions.example.json`:

```json
[
  { "q": "what's my PAN number?", "expect_contains": "1234F" },
  { "q": "send my 10th marksheet", "expect_tool": "send_doc", "expect_doc_type": "marksheet" },
  { "q": "send my voter ID", "expect": "not_found" }
]
```

`EvalRunner` prints the score, the failures, model name and token totals. Keep a results log in `evals/results.md` (gitignored if it contains personal data) to compare runs.

## Running

```bash
cp .env.example .env
mvn -B verify
mvn spring-boot:run
mvn spring-boot:run -Dspring-boot.run.arguments=ingest   # one-shot ingest, then exit
# or
docker compose up --build
docker compose run --rm docbot ingest
docker compose --profile ocr up --build      # adds Ollama (M2)
```

**Google OAuth (first run).** Create an OAuth client of type *Desktop app* in Google Cloud Console, enable the Drive API, and save the client JSON at `GOOGLE_CREDENTIALS_PATH`. The first Drive call logs a consent URL; open it, approve read-only Drive access, and Google redirects to `http://localhost:8888/Callback`. The refresh token is then saved in `GOOGLE_TOKENS_DIR`. Do this first run with `mvn spring-boot:run` on your own machine (the callback can't reach a container), then copy `data/tokens` to the server.

While the OAuth consent screen is in *Testing* status, Google expires refresh tokens after 7 days. For long-running use, set the app to *In production* (for a personal app this only shows an "unverified app" warning on consent).

## Deployment (Milestone 2)

1. Oracle Cloud Always Free Ampere A1 VM, Ubuntu LTS, SSH key login only.
2. Install Docker; clone the repo; copy `.env` and Google credentials over SSH.
3. `docker compose --profile ocr up -d --build`.
4. Cron or a scheduled Spring job copies `data/docbot.db` to Drive nightly.
5. Logs: `docker compose logs -f docbot`.
