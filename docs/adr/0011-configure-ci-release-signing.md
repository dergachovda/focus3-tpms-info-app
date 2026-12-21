---
id: "0011"
status: "accepted"
title: "Configure Release Keystore and GitHub Secrets for Signed CI Release APKs"
created: "2026-12-21T19:27:13Z"
tags: ["ci", "release", "signing"]
symptoms: []
verification: ["gh secret list", "zipalign + apksigner sign + apksigner verify --verbose on app-release-unsigned.apk"]
spec_impact: "none"
---

# ADR-0011: Configure Release Keystore and GitHub Secrets for Signed CI Release APKs

## Context

`ADR-0010` added optional CI release APK signing to `.github/workflows/release.yml`, but without the four GitHub Actions Secrets configured, releases published only an ~18 MB debug APK and an unsigned release APK (`focus3-tpms-<tag>-release-unsigned.apk`) that Android cannot install directly.

## Decision

- Generated a dedicated PKCS12 RSA-4096 Android release keystore (`focus3-tpms-release.jks`, alias `focus3-tpms-release`, validity 10,000 days) strictly outside the Git repository (`C:\Users\DmytroDerhachov\.android\focus3-tpms-release.jks`) with NTFS permissions restricted to the local user.
- Public signing certificate SHA-256 fingerprint:
  `F2:D0:0F:34:CE:AD:08:26:07:07:D3:24:AD:88:0E:EB:1E:B8:DF:27:A0:1E:6E:B7:A7:02:03:9D:E7:B9:FA:74`
- Uploaded all four repository secrets to GitHub Actions via `gh secret set` over standard input (zero secret exposure in shell arguments, logs, or repository files):
  - `ANDROID_KEYSTORE_BASE64`
  - `ANDROID_KEYSTORE_PASSWORD`
  - `ANDROID_KEY_ALIAS`
  - `ANDROID_KEY_PASSWORD`
- Verified end-to-end Base64 decode -> `zipalign -f -p 4` -> `apksigner sign` -> `apksigner verify --verbose` locally against `app-release-unsigned.apk` (1,449,838 bytes, APK Signature Scheme v2 + v3 verified, 1 signer).
- Kept `app/build.gradle.kts` completely unchanged so F-Droid builds remain 100% FOSS and clean.

## Alternatives Considered

- **Configuring `signingConfigs` in `app/build.gradle.kts`** — rejected (per `ADR-0010`) to keep Gradle build files free of signing secret plumbing and fully compatible with F-Droid's own signing pipeline.

## Consequences

- Starting from the next release tag (`v0.1.0dev4`+), `.github/workflows/release.yml` will publish a compact (~1.45 MB) signed `focus3-tpms-<tag>-release.apk` supporting seamless in-place Android upgrades across GitHub Releases.
- Follow-up: keep an offline backup of `focus3-tpms-release.jks`, move credentials from the temporary local `.txt` into a password manager and delete the `.txt`, and verify the signed CI artifact on `v0.1.0dev4`.

## Learnings

- When uploading GitHub Secrets via `gh secret set` from PowerShell 5.1, writing exact bytes via `ProcessStartInfo.StandardInput.Write(...)` avoids unintended trailing `\r\n` characters that PowerShell piping can append to password/alias values.
