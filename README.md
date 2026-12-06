# DocBot

A personal Telegram bot that keeps track of my documents.

I keep scans and PDFs of my documents (PAN, Aadhaar, passport, marksheets, payslips, insurance, bills) in a Google Drive folder. DocBot reads that folder, works out what each document is, and pulls out the useful details: names, ID numbers, issue and expiry dates.

Then I can just message it on Telegram:

- "Send me my PAN card" → it sends the file.
- "When does my passport expire?" → it answers from the document.
- "Is anything expiring in the next six months?" → it checks everything and tells me.
- "Do I have my 12th marksheet?" → it says yes and offers to send it, or says it isn't indexed.

It only talks to me. The documents never leave my Google Drive except when I ask for one to be sent.

## Why it exists

1. **Useful:** no more scrolling through Drive or my phone gallery to find a document.
2. **Learning:** it's a small, real project for learning how AI applications are built: reading documents with vision models, an agent that decides which tools to use, MCP, and evals that measure whether changes help.

## How it works, in one paragraph

A background job watches the Drive folder. Each new file is read (directly if it's a digital PDF, with OCR or a vision model if it's a scan), turned into structured data, checked, and saved in a small local database. When I message the bot, an AI agent reads my question, decides which tools to use (search, look up details, send a file), and replies. Details are in [`docs/architecture.md`](docs/architecture.md).

## Status

Early development. See [`docs/roadmap.md`](docs/roadmap.md) for the stage-by-stage plan and [`CHANGELOG.md`](CHANGELOG.md) for what's done.

## Quick start

Requirements: Java 21, Maven 3.9+, Docker (optional), a Telegram bot token, Google Drive API credentials, an LLM API key.

```bash
cp .env.example .env        # fill in the values
mvn -B verify               # build and test
mvn spring-boot:run         # or: docker compose up --build
```

Full setup and configuration: [`docs/technical.md`](docs/technical.md).

## Documentation

| Doc | What's in it |
|---|---|
| [`docs/architecture.md`](docs/architecture.md) | Components, data flow, diagrams |
| [`docs/technical.md`](docs/technical.md) | Stack, configuration, data model, tools, evals, deployment |
| [`docs/roadmap.md`](docs/roadmap.md) | Stage-wise implementation plan |
| [`docs/development.md`](docs/development.md) | Git workflow, commits, versioning, releases |
| [`docs/decisions/`](docs/decisions/) | Architecture decision records |
| [`CLAUDE.md`](CLAUDE.md) | Instructions for AI coding assistants working in this repo |

## License

Personal project. All rights reserved unless a license file is added.
