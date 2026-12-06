# Development workflow

## Branching

- `main` is always buildable.
- Work on short-lived branches: `feat/<topic>`, `fix/<topic>`, `docs/<topic>`, `chore/<topic>`.
- Merge to `main` with a squash or a clean rebase; delete the branch.

## Commits

[Conventional Commits](https://www.conventionalcommits.org/):

```
feat(agent): add search_docs tool
fix(ingest): handle PDFs without a text layer
docs: describe tool contracts
chore(deps): bump sqlite-jdbc
test(store): cover doc_fields upsert
```

Scopes match packages: `agent`, `tools`, `ingest`, `drive`, `llm`, `store`, `telegram`, `evals`, `config`, plus `docker`, `ci`, `deps`.

## Versioning

[Semantic Versioning](https://semver.org/), tied to roadmap stages while in `0.x`:

| Version | Meaning |
|---|---|
| `0.0.x` | Scaffold and setup |
| `0.1.0` | Stage 1 gate passed |
| `0.2.0` | Stage 2 gate passed |
| `0.3.0` | Stage 3 gate passed |
| `0.x.y` patch | Fixes within a stage |
| `1.0.0` | Stable unattended personal use |

The version lives in `pom.xml` (`<version>`). Between releases it carries `-SNAPSHOT`.

## Releasing

1. Move `[Unreleased]` entries in `CHANGELOG.md` under a new version heading with the date.
2. Set `pom.xml` version to the release (drop `-SNAPSHOT`).
3. Commit: `chore(release): v0.1.0`.
4. Tag: `git tag -a v0.1.0 -m "Stage 1: ask my 10 documents"` and push tags.
5. Bump `pom.xml` to the next `-SNAPSHOT` (e.g. `0.2.0-SNAPSHOT`) and commit.

Docker images are tagged with the same version: `docbot:0.1.0`.

## Changelog

[Keep a Changelog](https://keepachangelog.com/) format. Every user-visible change adds a line under `[Unreleased]` in the same commit (`Added`, `Changed`, `Fixed`, `Removed`, `Security`).

## Decision records

Significant design decisions get an ADR in `docs/decisions/NNNN-title.md` (context, decision, consequences). Supersede rather than edit an accepted ADR.

## Secrets and personal data

- `.env`, `data/`, `credentials*.json`, `evals/questions.json` and `evals/results.md` are gitignored.
- Test fixtures are synthetic documents only.
- Before pushing, check `git diff --staged` for tokens or ID numbers.
