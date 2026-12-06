# 0005: Cheap-first extraction routing

- Status: Accepted (applies from Stage 2)
- Date: 2026-12-06

## Context
Cloud vision models read documents well but cost money and send identity documents to third parties. Digital PDFs already contain exact text; small local OCR models handle clean scans well.

## Decision
Route each file: PDFBox for digital PDFs, OpenCV + local GLM-OCR for scans, cloud vision (`deepseek-flash`) only when validation fails, and the owner as the last resort. Types in `docbot.privacy.local-only-types` never go to a cloud model.

## Consequences
- Most files cost nothing and stay on my machine.
- More moving parts than a single vision call; Stage 1 uses the single call to set a quality baseline first.
- Evals decide how much traffic each route should take.
