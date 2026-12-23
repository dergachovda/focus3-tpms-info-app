---
id: "0026"
status: "accepted"
title: "Bilingual Community Post, Issue Templates, and Log Export Manuals"
created: "2026-12-23T12:59:30Z"
tags: ["docs", "community", "github", "logging"]
symptoms: []
verification: []
spec_impact: "none"
---

# ADR-0026: Bilingual Community Post, Issue Templates, and Log Export Manuals

## Context

Sharing Focus 3 TPMS (`v1.0.0`) with Ford Focus 3 Telegram communities and F-Droid/GitHub users requires a clear, low-friction way for users to report bugs, propose features, and attach diagnostic OBD-II logs—otherwise reports scatter across chat threads without actionable device/adapter context or logs.

## Decision

- Added bilingual user manuals in `docs/`: [`docs/REPORTING_ISSUES.md`](../REPORTING_ISSUES.md) (English) and [`docs/REPORTING_ISSUES_UK.md`](../REPORTING_ISSUES_UK.md) (Ukrainian), cross-linked at the top and linked from `README.md`.
- Added unified bilingual (`EN / UK`) GitHub Issue Forms in `.github/ISSUE_TEMPLATE/` (`bug_report.yml`, `feature_request.yml`, and `config.yml`) with guided fields for app version, device/head-unit, ELM327 adapter, Focus 3 details, and log attachment instructions.
- Documented the exact current UI labels (`Settings -> Developer & Diagnostics`: **Debug Mode**, **Log Retention**, **Mask MAC Addresses on Export**, **Send Logs to Dev Team** -> `focus3-tpms-logs-*.zip`, plus `OBD Log -> Copy` and `dergachovda@gmail.com` email fallback).
- Stored ready-to-publish Ukrainian and English Telegram/community post drafts in `.ipd/40_docs/0026-telegram-community-post.md`.

## Alternatives Considered

- **Separate English and Ukrainian GitHub Issue templates** — rejected to avoid duplicating maintenance across 4+ YAML files; unified `EN / UK` labels in `bug_report.yml` and `feature_request.yml` keep one triage flow.
- **Ukrainian-only manual** — rejected so international GitHub and F-Droid users have full English documentation alongside the Ukrainian community guide.

## Consequences

- Community members in both Ukrainian and English can follow step-by-step instructions to enable `Debug Mode`, export masked `focus3-tpms-logs-*.zip` archives, and attach them to structured GitHub Issues.
- No application code, Gradle config, or F-Droid compliance surface was modified (`spec_impact: none`).

## Learnings

- Keeping community announcement drafts in `.ipd/40_docs/` while placing evergreen user manuals in `docs/` keeps the repository root and `docs/` clean.
- Links in community posts pointing to `blob/main/docs/REPORTING_ISSUES*.md` should be published after merging/pushing these docs to `main`.
