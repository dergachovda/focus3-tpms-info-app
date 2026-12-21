# AGENTS.md — Focus 3 TPMS Info App

Agent operating manual for **Focus 3 TPMS**, a 100% FOSS Android app for reading Ford Focus 3 per-wheel tire pressures via OBD-II, targeting **F-Droid**.

## Document Ownership

Keep documentation cleanly separated by layer—do not duplicate content across these files:

| Document | Layer / Responsibility |
|----------|------------------------|
| [AGENTS.md](AGENTS.md) | **How we work:** agent guardrails, engineering/verification rules, Git branching & release versioning, CI/release automation, and workflow runbooks |
| [SPEC.md](SPEC.md) | **What we build:** product goal, verified OBD-II/UDS protocol & formulas, F-Droid compliance checklist, app architecture, and implementation roadmap |
| [docs/adr/index.md](docs/adr/index.md) | **Why decisions were made:** accepted Architecture Decision Records (`ADR-0001`+) |

## Guardrails

- **F-Droid / FOSS compliance:** Never add GMS, Firebase, Crashlytics, Play Core, proprietary SDKs, closed-source binaries, or non-standard Maven repositories; keep `dependenciesInfo` disabled in `app/build.gradle.kts` (see [SPEC.md §4](SPEC.md#4-f-droid-compliance-requirements-day-1-constraints) for the full compliance checklist).
- **No secrets:** Never commit keystores, signing passwords, or local credentials.
- **Git safety:** Keep commits small, focused, and buildable. Never run `git commit`, `git merge`, `git tag`, or `git push` without explicit user approval.

## Engineering & Verification Rules

- **Offline-first transport:** Keep OBD-II I/O behind `ObdTransport` with `MockObdTransport` so protocol parsing and UI work remain testable without a vehicle.
- **Protocol tests:** Unit-test all ELM327 / UDS `22` frame parsing and pressure conversion changes.
- **Build verification:** Run `./gradlew testDebugUnitTest assembleDebug` for feature/fix changes, and `./gradlew testDebugUnitTest assembleDebug assembleRelease` for release or pre-release preparation.
- **Reference specs:** Follow [SPEC.md](SPEC.md) for OBD-II protocol details, app architecture, and Fastlane store listing layout.

## Git Workflow & Release Versioning

### Branch & Tag Matrix

| Branch | Purpose | Merges From | Merge Strategy | Tags |
|--------|---------|-------------|----------------|------|
| `main` | Stable releases only | `release-v<major>` | Merge commit (`--no-ff`) | `vX.Y.Z` (F-Droid tracked) |
| `develop` | Default working / integration branch | `feature/*`, `release-v<major>` | Squash (`feature/*`), `--no-ff` (`release-v<major>`) | `vX.Y.ZdevN`, `vX.Y.ZrcN` |
| `feature/*` | Features and bug fixes | Branched from `develop` | Squash-merged into `develop` | — |
| `release-v<major>` | Stable major release & maintenance line (e.g., `release-v0`; created only for stable releases, not dev/rc) | `develop`, `hotfix/*` | `--no-ff` (`develop`), squash (`hotfix/*`) | — *(promoted to `main` for `vX.Y.Z`)* |
| `hotfix/*` | Urgent fixes for an active release line | Branched from `release-v<major>` | Squash into `release-v<major>`, then `--no-ff` to `main` and `develop` | `vX.Y.Z` (on `main`) |

### Versioning & CI Automation

- **Version parity:** `versionName` in `app/build.gradle.kts` must match the tag without the leading `v` (`X.Y.Z`, `X.Y.ZdevN`, or `X.Y.ZrcN`).
- **Monotonic release metadata:** Strictly increment `versionCode` on every release/pre-release and add `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt` (`<= 500` chars). *(Historical pre-convention tag `v0.1.0-beta.1` remains as-is in Git history.)*
- **CI (`.github/workflows/ci.yml`):** Runs `./gradlew testDebugUnitTest assembleDebug --no-daemon` on pushes and PRs targeting `main`, `develop`, and `release-v*`.
- **Releases (`.github/workflows/release.yml`):** Triggers on `v*` tags (or manual `workflow_dispatch`), fails fast if the tag's release already exists (immutable-release safe), validates tag format, `versionName` parity, and Fastlane changelog length (`<= 500` chars), builds debug & release APKs (aligning and signing `focus3-tpms-<tag>-release.apk` via Android SDK `zipalign`/`apksigner` when all four optional GitHub Secrets `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD` are set, otherwise publishing `focus3-tpms-<tag>-release-unsigned.apk`), generates `SHA256SUMS.txt`, backs up `dist/*` as a 30-day workflow artifact, and publishes the GitHub Release via `gh release create` with Fastlane changelog + auto-generated notes (`--prerelease --latest=false` for `devN`/`rcN`, `--latest` for `vX.Y.Z`).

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

2. **Dev / RC Pre-Release (`vX.Y.ZdevN` or `vX.Y.ZrcN` on `develop`)**
   *(Tagged directly on `develop`; do not create a `release-v<major>` branch for dev or RC pre-releases.)*
   1. Confirm you are on `develop` with intended changes ready.
   2. Bump `versionCode` (+1, strictly increasing) and set `versionName = "X.Y.ZdevN"` (or `"X.Y.ZrcN"`) in `app/build.gradle.kts`.
   3. Add `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt` (`<= 500` chars) and update `**Status:**` in `SPEC.md` if appropriate.
   4. Verify `./gradlew testDebugUnitTest assembleDebug assembleRelease` and confirm `versionName` matches the tag without `v`.
   5. Present the diff/summary and ask explicit user approval to commit, tag, and push.
   6. After approval:
      ```text
      git commit -m "chore(release): prepare vX.Y.ZdevN"
      git tag -a vX.Y.ZdevN -m "Release vX.Y.ZdevN"
      git push origin develop
      git push origin vX.Y.ZdevN
      ```
      *(Replace `devN` with `rcN` for release candidates. Triggers `.github/workflows/release.yml` as a GitHub Pre-release.)*

3. **Stable Release (`vX.Y.Z` via `release-v<major>` -> `main`)**
   1. Create `release-v<major>` from `develop` if missing, or merge `develop` into `release-v<major>`:
      ```text
      git checkout -b release-v<major> develop
      # or if release-v<major> already exists:
      git checkout release-v<major>
      git merge --no-ff develop
      ```
   2. On `release-v<major>`, bump `versionCode` (+1), set `versionName = "X.Y.Z"` in `app/build.gradle.kts`, add `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt` (`<= 500` chars), and update `**Status:**` in `SPEC.md`.
   3. Verify `./gradlew testDebugUnitTest assembleDebug assembleRelease` and F-Droid compliance ([SPEC.md §4](SPEC.md#4-f-droid-compliance-requirements-day-1-constraints)).
   4. Ask explicit user approval to commit, promote, tag, and push.
   5. After approval:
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

4. **Hotfix Release (`hotfix/*` -> `release-v<major>` -> `main` + `develop`)**
   1. Branch `hotfix/<slug>` from `release-v<major>`:
      ```text
      git checkout release-v<major>
      git checkout -b hotfix/<slug>
      ```
   2. Implement the fix, bump `versionCode` (+1) and patch `versionName = "X.Y.Z"` in `app/build.gradle.kts`, and add `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt` (`<= 500` chars).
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