---
id: "0008"
status: "accepted"
title: "Git Branching Workflow and Release Versioning Convention"
created: "2026-12-21T15:12:34Z"
tags: ["git", "workflow", "release"]
symptoms: []
verification: ["./gradlew.bat testDebugUnitTest assembleDebug"]
spec_impact: "minor"
---

# ADR-0008: Git Branching Workflow and Release Versioning Convention

## Context

The repository already had a `develop` branch alongside `main` and a historical pre-release tag `v0.1.0-beta.1`, but no documented branching model, merge strategy, or consistent pre-release/release versioning scheme. `.github/workflows/ci.yml` only ran on `main`, `.github/workflows/release.yml` only checked `[[ "${TAG}" == *-* ]]` for pre-releases without validating tag format or `versionName` parity, and `app/build.gradle.kts` still carried `0.1.0-beta.1`.

## Decision

- **Branching & Promotion Model:**
  - `main`: stable releases only (`vX.Y.Z`).
  - `develop`: default working / integration branch (`vX.Y.ZdevN`).
  - `feature/*`: branched from `develop` and merged back via **squash merge**.
  - `release-v<major>` (e.g., `release-v0`): long-lived major release stabilization & maintenance branch promoted from `develop` via **merge commit (`--no-ff`)**, hosting release candidates (`vX.Y.ZrcN`) and promoted to `main` via **merge commit (`--no-ff`)**.
  - `hotfix/*`: urgent fixes branched from `release-v<major>`, merged back into `release-v<major>` via **squash merge**, promoted `release-v<major> -> main` via **merge commit (`--no-ff`)**, and back-merged `release-v<major> -> develop` via **merge commit (`--no-ff`)**.
- **Versioning & Tagging:**
  - `v`-prefixed tags: `vX.Y.Z` (stable), `vX.Y.ZdevN` (dev/beta), `vX.Y.ZrcN` (release candidate), with `versionName` matching `${TAG#v}`, strictly increasing `versionCode`, and matching `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt`.
  - F-Droid tracks stable `vX.Y.Z` tags (`^v[0-9]+\.[0-9]+\.[0-9]+$`) on `main`.
- **Implementation:**
  - Documented conventions in `AGENTS.md` and `SPEC.md` (including `SPEC.md` architecture & implementation plan alignment with ADRs `0001`–`0008`).
  - Updated `.github/workflows/ci.yml` to trigger on `main`, `develop`, and `release-v*`, and `.github/workflows/release.yml` to validate tag format, classify `devN`/`rcN` as pre-releases, and verify `versionName` matches the tag.
  - Bumped `app/build.gradle.kts` to `versionCode = 2`, `versionName = "0.1.0dev2"` and added `fastlane/metadata/android/en-US/changelogs/2.txt`.

## Alternatives Considered

- **Unprefixed tags (`0.1.0`, `0.1.0dev1`)** — rejected to stay consistent with the existing `v0.1.0-beta.1` tag and standard F-Droid `v*` tag filters.
- **Hotfix branches directly off `main` without `release-v<major>`** — rejected in favor of long-lived `release-v<major>` branches so major release lines can stabilize RCs and hotfixes cleanly before promoting to `main`.

## Consequences

- CI validates `develop` and `release-v*` before changes ever reach `main`.
- Release tags cannot drift from `app/build.gradle.kts` `versionName`, and F-Droid only picks up stable `vX.Y.Z` releases.
- Historical tag `v0.1.0-beta.1` remains supported in `release.yml` for manual re-dispatch if needed.
