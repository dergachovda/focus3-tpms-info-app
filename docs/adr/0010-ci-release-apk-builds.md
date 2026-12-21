---
id: "0010"
status: "accepted"
title: "Immutable-Release-Safe CI APK Builds and Optional Signing"
created: "2026-12-21T15:48:50Z"
tags: ["ci", "release", "github-actions"]
symptoms: ["Cannot upload asset focus3-tpms-v0.1.0dev2-debug.apk to an immutable release"]
verification: ["./gradlew testDebugUnitTest assembleDebug assembleRelease --no-daemon"]
spec_impact: "none"
---

# ADR-0010: Immutable-Release-Safe CI APK Builds and Optional Signing

## Context

GitHub Actions `Release APK` run `50835081155` for tag `v0.1.0dev2` passed unit tests and built both `app-debug.apk` and `app-release-unsigned.apk`, then failed at `Publish GitHub Release` (`softprops/action-gh-release@v2`) with:

`Cannot upload asset focus3-tpms-v0.1.0dev2-debug.apk to an immutable release.`

Because the repository has **GitHub Immutable Releases** enabled, `softprops/action-gh-release@v2` publishes the release before uploading assets, causing GitHub to reject asset uploads immediately. Once published as immutable (`v0.1.0dev2` with 0 assets), neither the release nor its tag can be modified.

## Decision

Updated `.github/workflows/release.yml` and documented the release automation in `AGENTS.md` (`### Versioning & CI Automation`) while keeping `app/build.gradle.kts` and `SPEC.md` untouched:

- **Immutable-release-safe publishing:** Replaced `softprops/action-gh-release@v2` with GitHub CLI `gh release create` (`GH_TOKEN: ${{ github.token }}`), which creates a draft release, uploads all assets, and publishes only after all uploads succeed (`--prerelease --latest=false` for `devN`/`rcN`, `--latest` for `vX.Y.Z`).
- **Early pre-flight check:** Added `gh release view "${TAG}"` before checkout/build to fail fast if a release for the tag already exists.
- **Metadata & Fastlane validation:** Extract `versionName` and `versionCode` from `app/build.gradle.kts`, verify `versionName == ${TAG#v}`, validate `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt` is `<= 500` characters when present, and prepend it to `--generate-notes`.
- **Optional CI release APK signing (F-Droid safe):** Support four optional GitHub Secrets (`ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`) using pre-installed Android SDK `zipalign` and `apksigner` in CI only—keeping `app/build.gradle.kts` free of signing configs or secret references. When all four secrets are set, decode the keystore to `${RUNNER_TEMP}/release.keystore`, align/sign/verify `focus3-tpms-<tag>-release.apk`, and clean up `${RUNNER_TEMP}` unconditionally (`if: always()`). When none are set, fall back to `focus3-tpms-<tag>-release-unsigned.apk` (partial secrets fail fast).
- **Checksums & artifact backup:** Generate `dist/SHA256SUMS.txt` and upload `dist/*` via `actions/upload-artifact@v4` (30-day retention) before publishing the GitHub Release.

## Alternatives Considered

- **Disable GitHub Immutable Releases** — rejected because immutable releases protect published tags and assets from tampering.
- **Configure `signingConfigs` in `app/build.gradle.kts`** — rejected to keep the Gradle build 100% clean and reproducible for F-Droid without secret env plumbing.

## Consequences

- Future release tags (`v0.1.0dev3`+) will atomically attach debug/release APKs and `SHA256SUMS.txt` to immutable GitHub Releases, with workflow artifact backups even if release creation fails.
- Because `v0.1.0dev2` is already published and immutable with 0 assets, end-to-end GitHub Actions verification requires cutting `v0.1.0dev3` (`versionCode = 3`).

## Learnings

- Always pass `github.event.inputs.*` and `secrets.*` to workflow `run:` scripts via `env:` rather than direct `${{ ... }}` interpolation.
- Under `set -euo pipefail`, use explicit `if [ -n ... ]; then ...; fi` blocks instead of `[ -n ... ] && ...` so unset checks do not abort the step.
