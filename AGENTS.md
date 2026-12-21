# AGENTS.md — Focus 3 TPMS Info App

## Project Overview

100% FOSS Android app for reading and displaying real-time per-wheel tire pressure (TPMS) on a **Ford Focus 3** via an OBD-II adapter (ELM327 / Vgate vLinker FD+), targeting publication on **F-Droid**.

## Key Documents

| Document | Purpose |
|----------|---------|
| [SPEC.md](SPEC.md) | Full specification, OBD-II/UDS PIDs, architecture, F-Droid checklist, and implementation plan |
| [docs/adr/index.md](docs/adr/index.md) | Architecture Decision Records (ADRs) index |

## Hard Constraints (F-Droid Compliance)

- **100% FOSS only:** Never add Google Play Services (GMS), Firebase, Crashlytics, Play Core, proprietary analytics/ads, or closed-source JARs/AARs.
- **Allowed Maven repositories:** `mavenCentral()` and `google()` (open-source AndroidX / Jetpack Compose artifacts only).
- **Clean APK metadata:** Keep `dependenciesInfo { includeInApk = false; includeInBundle = false }` in `app/build.gradle.kts` so F-Droid's scanner passes.
- **No secrets in repo:** Never commit keystores, signing passwords, or local credentials.

## Tech Stack & Architecture Conventions

- **Language & UI:** Kotlin + Jetpack Compose + Material 3 (AndroidX only), Gradle Kotlin DSL (`.kts`).
- **Offline-first testing:** Keep OBD-II transport behind an `ObdTransport` interface with a `MockObdTransport` so all protocol parsing and UI work can be developed and tested without a car.
- **Protocol parsing:** Unit-test all ELM327 / UDS `22` hex frame parsing and BAR/PSI conversion formulas.
- **Store metadata:** Maintain F-Droid Fastlane metadata under `fastlane/metadata/android/en-US/`.

## Git Rules

- **Branching Model:**
  - `main`: stable releases only (`vX.Y.Z`).
  - `develop`: default working / integration branch (`vX.Y.ZdevN`).
  - `feature/*`: branched from `develop` and merged back into `develop` via **squash merge**.
  - `release-v<major>` (e.g., `release-v0`): long-lived major release stabilization & maintenance branch promoted from `develop` via **merge commit (`--no-ff`)**, hosting release candidates (`vX.Y.ZrcN`) and promoted to `main` via **merge commit (`--no-ff`)**.
  - `hotfix/*`: urgent fixes branched from `release-v<major>`, merged back into `release-v<major>` via **squash merge**, promoted `release-v<major> -> main` via **merge commit (`--no-ff`)**, and back-merged `release-v<major> -> develop` via **merge commit (`--no-ff`)** so `develop` does not regress.
- **Release & Pre-Release Versioning:**
  - Stable release: `X.Y.Z` / Git tag `vX.Y.Z` (tagged on `main`).
  - Dev / Beta build: `X.Y.ZdevN` / Git tag `vX.Y.ZdevN` (tagged on `develop`).
  - Release Candidate: `X.Y.ZrcN` / Git tag `vX.Y.ZrcN` (tagged on `release-v<major>`).
  - `versionName` in `app/build.gradle.kts` must match the tag without the leading `v`; `versionCode` must strictly increase on every release/pre-release; add `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt`.
- Do not commit or push without explicit user approval.
- Keep commits small, focused, and buildable.
