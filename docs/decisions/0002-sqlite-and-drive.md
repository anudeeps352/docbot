# 0002: Google Drive as source of truth, SQLite as index

- Status: Accepted
- Date: 2026-12-06

## Context
The documents already live in Google Drive, which I can open from any device. The app has one user and a few hundred documents at most.

## Decision
Keep original files only in Drive. Store extracted data in a single SQLite file. No object storage, no database server, no vector database at the start.

## Consequences
- No extra storage cost; the index can be rebuilt from Drive at any time.
- Backup is copying one file.
- If plain search misses documents, add `sqlite-vec` embeddings in the same file.
