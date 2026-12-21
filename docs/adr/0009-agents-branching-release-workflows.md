---
id: "0009"
status: "accepted"
title: "Inline Branching and Release Workflow Runbooks in AGENTS.md"
created: "2026-12-21T15:19:10Z"
tags: ["agents", "git", "release"]
symptoms: []
verification: []
spec_impact: "none"
---

# ADR-0009: Inline Branching and Release Workflow Runbooks in AGENTS.md

## Context

`ADR-0008` defined the repository's branching model (`main`, `develop`, `release-v<major>`, `feature/*`, `hotfix/*`) and `v`-prefixed versioning scheme (`vX.Y.Z`, `vX.Y.ZdevN`, `vX.Y.ZrcN`), but `AGENTS.md` only listed the rules declaratively. Each release request still required re-explaining the exact sequence of version bumps, Fastlane changelog creation, Gradle verification, branch merges, annotated tags, and approval checkpoints.

## Decision

- Added a `### Standard Workflows (Runbooks)` section directly in `AGENTS.md` with 5 numbered, copy-paste-ready runbooks:
  1. Feature / Fix (`feature/*` -> `develop` via squash merge)
  2. Dev / Beta Release (`vX.Y.ZdevN` on `develop`)
  3. Release Candidate (`vX.Y.ZrcN` on `release-v<major>`)
  4. Stable Release (`vX.Y.Z` on `main` + `--no-ff` back-merge to `develop`)
  5. Hotfix Release (`hotfix/*` -> `release-v<major>` -> `main` + `--no-ff` back-merge to `develop`)
- Kept Fastlane changelog (`<versionCode>.txt`) and strictly increasing `versionCode` requirements consistent across all release and pre-release runbooks.
- Used separate-line commands (compatible with both Windows PowerShell 5.1 and bash) and explicit user-approval gates before any `git commit`, `git merge`, `git tag`, or `git push`.

## Alternatives Considered

- **Separate `docs/release-workflow.md` linked from `AGENTS.md`** — adds an extra file read on every release request; keeping the concise runbooks inline in `AGENTS.md` ensures they are always loaded in agent context automatically.

## Consequences

- Any agent can execute dev, RC, stable, or hotfix releases consistently from a short user prompt without needing repeated instructions.
- `AGENTS.md` remains concise (~138 lines) while serving as the single source of truth for day-to-day execution.
