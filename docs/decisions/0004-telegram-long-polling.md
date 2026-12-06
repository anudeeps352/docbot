# 0004: Telegram long-polling instead of webhooks

- Status: Accepted
- Date: 2026-12-06

## Context
Webhooks need a public HTTPS endpoint, a domain and a certificate. The bot has one user and low traffic.

## Decision
Use Telegram long-polling. Only messages from the owner's numeric user ID are processed.

## Consequences
- The VM exposes no inbound ports besides SSH.
- Slightly higher latency than webhooks, irrelevant for one user.
