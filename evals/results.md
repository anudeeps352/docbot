# Eval results

## Baseline — Stage 1 (v0.1.0)

| Run | Date | Model | Score | Notes |
|-----|------|-------|-------|-------|
| 1 | 2026-12-17 | deepseek-flash | 7/10 | Passport and Aadhaar "not found" phrases not matched by scorer; DOB wrong (doc 25 had 2001 instead of 2002 — vision extraction error) |
| 2 | 2026-12-17 | deepseek-flash | 10/10 | After fixing scorer keywords and correcting doc 25 DOB |

### Known issues

- Doc 25 (JEE Advanced 2021 Registration Receipt) was extracted with DOB `2001-01-25` instead of `2002-01-25` by `deepseek-flash`. Manually corrected in SQLite. Root cause: vision model misread the date. Systemic fix (better prompts, cross-validation) deferred to Stage 2.
- DOB question is fragile: 12 docs have the correct DOB, but if the agent picks a doc with a wrong extraction it will fail. Cross-document validation would catch this.
