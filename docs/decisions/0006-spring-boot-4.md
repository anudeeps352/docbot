# 0006: Spring Boot 4 instead of 3

- Status: Accepted
- Date: 2026-12-06

## Context
The scaffold pinned Spring Boot 3.5.0, chosen without network access. Checked against Maven Central on 2026-12-06: the 3.5 line's open-source support ended in mid-2026 (last patch 3.5.16), and the current release is 4.2.0. Stage 3 plans to use Spring AI, and Spring AI 2.x requires Spring Boot 4.

## Decision
Use Spring Boot 4.2.x. Use dependency versions managed by the Boot BOM where possible (for example `sqlite-jdbc`, Jackson). Jackson 3 (`tools.jackson.*`) is the JSON library.

## Consequences
- Free security fixes, and Stage 3 needs no Boot upgrade.
- Jackson 3 package names (`tools.jackson.databind`) differ from many older tutorials (`com.fasterxml.jackson.databind`). Annotations still live in `com.fasterxml.jackson.annotation`.
- Some Boot 3-era examples online won't match exactly (auto-configuration was split into smaller modules in Boot 4).
