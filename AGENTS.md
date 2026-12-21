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

### Standard Workflows (Runbooks)

Follow these exact steps when asked to create a feature, release, or hotfix. Always pause for explicit user approval before running `git commit`, `git merge`, `git tag`, or `git push`.

1. **Feature / Fix (`feature/*` -> `develop`)**
   1. Branch `feature/<slug>` from an up-to-date `develop`:
      ```text
      git checkout develop
      git checkout -b feature/<slug>
      ```
   2. Implement changes and verify with `./gradlew testDebugUnitTest assembleDebug`.
   3. Ask user approval before committing, merging, or pushing.
   4. After approval, squash-merge into `develop` and clean up:
      ```text
      git checkout develop
      git merge --squash feature/<slug>
      git commit -m "feat(<scope>): <summary>"
      git branch -d feature/<slug>
      ```

2. **Dev / Beta Release (`vX.Y.ZdevN` on `develop`)**
   1. Confirm you are on `develop` with intended changes ready.
   2. Bump `versionCode` (+1, strictly increasing) and set `versionName = "X.Y.ZdevN"` in `app/build.gradle.kts`.
   3. Add `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt` (<= 500 chars) and update `**Status:**` in `SPEC.md` if appropriate.
   4. Verify `./gradlew testDebugUnitTest assembleDebug` and confirm `versionName` matches `X.Y.ZdevN`.
   5. Present the diff/summary and ask explicit user approval to commit, tag, and push.
   6. After approval:
      ```text
      git commit -m "chore(release): prepare vX.Y.ZdevN"
      git tag -a vX.Y.ZdevN -m "Release vX.Y.ZdevN"
      git push origin develop
      git push origin vX.Y.ZdevN
      ```
      *(Pushing `vX.Y.ZdevN` triggers `.github/workflows/release.yml` as a GitHub Pre-release.)*

3. **Release Candidate (`vX.Y.ZrcN` on `release-v<major>`)**
   1. Create `release-v<major>` from `develop` if missing, or merge `develop` into `release-v<major>`:
      ```text
      git checkout -b release-v<major> develop
      # or if release-v<major> already exists:
      git checkout release-v<major>
      git merge --no-ff develop
      ```
   2. Bump `versionCode` (+1), set `versionName = "X.Y.ZrcN"` in `app/build.gradle.kts`, and add `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt` (<= 500 chars).
   3. Verify `./gradlew testDebugUnitTest assembleDebug assembleRelease`.
   4. Ask explicit user approval to commit, tag, and push.
   5. After approval:
      ```text
      git commit -m "chore(release): prepare vX.Y.ZrcN"
      git tag -a vX.Y.ZrcN -m "Release vX.Y.ZrcN"
      git push origin release-v<major>
      git push origin vX.Y.ZrcN
      ```
      *(Triggers `.github/workflows/release.yml` as a GitHub Pre-release. Back-merge any stabilization fixes to `develop` via `git merge --no-ff release-v<major>`.)*

4. **Stable Release (`vX.Y.Z` on `main`)**
   1. On `release-v<major>` (merged from `develop` via `git merge --no-ff develop` if needed), bump `versionCode` (+1), set `versionName = "X.Y.Z"` in `app/build.gradle.kts`, add `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt` (<= 500 chars), and update `**Status:**` in `SPEC.md`.
   2. Verify `./gradlew testDebugUnitTest assembleDebug assembleRelease` and F-Droid compliance (no GMS/proprietary deps, `dependenciesInfo` disabled).
   3. Ask explicit user approval to commit, promote, tag, and push.
   4. After approval:
      ```text
      git commit -m "chore(release): prepare vX.Y.Z"
      git checkout main
      git merge --no-ff release-v<major>
      git tag -a vX.Y.Z -m "Release vX.Y.Z"
      git checkout develop
      git merge --no-ff release-v<major>
      git push origin release-v<major> main develop
      git push origin vX.Y.Z
      ```
      *(Triggers `.github/workflows/release.yml` as a full GitHub Release; F-Droid tracks `^v[0-9]+\.[0-9]+\.[0-9]+$` on `main`.)*

5. **Hotfix Release (`hotfix/*` -> `release-v<major>` -> `main` + `develop`)**
   1. Branch `hotfix/<slug>` from `release-v<major>`:
      ```text
      git checkout release-v<major>
      git checkout -b hotfix/<slug>
      ```
   2. Implement the fix, bump `versionCode` (+1) and patch `versionName = "X.Y.Z"` in `app/build.gradle.kts`, and add `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt` (<= 500 chars).
   3. Verify `./gradlew testDebugUnitTest assembleDebug assembleRelease`.
   4. Ask explicit user approval to commit, merge, tag, and push.
   5. After approval:
      ```text
      git checkout release-v<major>
      git merge --squash hotfix/<slug>
      git commit -m "fix(<scope>): <summary> (vX.Y.Z)"
      git checkout main
      git merge --no-ff release-v<major>
      git tag -a vX.Y.Z -m "Release vX.Y.Z"
      git checkout develop
      git merge --no-ff release-v<major>
      git branch -d hotfix/<slug>
      git push origin release-v<major> main develop
      git push origin vX.Y.Z
      ```
