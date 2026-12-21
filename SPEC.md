# Focus 3 TPMS Info App — Specification

**Repository:** `focus3-tpms-info-app`
**Origin:** Transferred from `personal-llm-assistant` (`IPD-0025`, `wiki/ford-focus-3-tpms-display.md`)
**Target Distribution:** F-Droid (100% Free & Open Source)
**Status:** `v0.1.0-beta.1` ready — awaiting Step 5 (in-car validation on Ford Focus 3)

---

## 1. Goal

Build a lightweight, 100% open-source Android app to read and display real-time per-wheel tire pressure (TPMS) from a **Ford Focus 3** via an OBD-II adapter (e.g., Vgate vLinker FD+ / ELM327), based on a proven Torque Pro custom PID configuration, and publish it on **F-Droid**.

## 2. Motivation

- Ford Focus 3 does not display individual wheel pressures on the factory instrument cluster (reserved by Ford for higher-tier models like Mondeo/Explorer without aftermarket IPC hardware such as UA_CompFord).
- Existing Android options are either paid/closed-source (Torque Pro, FORScan Lite) or require manual custom PID setup and generic gauge dashboards.
- A dedicated, zero-config FOSS app on F-Droid gives Ford Focus 3 owners a clean, privacy-respecting TPMS monitor with no proprietary dependencies.

---

## 3. Known OBD-II / TPMS Protocol Details

> **Source of truth:** Verified against working Torque Pro config in [`docs/torque-pro-focus3-tpms.csv`](docs/torque-pro-focus3-tpms.csv).

### Hardware & App Identity
- **Vehicle:** Ford Focus 3 (with factory/registered TPMS sensors)
- **OBD-II Adapter:** ELM327-compatible (recommended: Vgate vLinker FD+)
- **Primary Transport:** Bluetooth Classic (SPP/RFCOMM), with `MockObdTransport` for offline/emulator testing *(BLE / Wi-Fi TCP optional later)*
- **App Display Name:** `Focus 3 TPMS`
- **Application ID:** `io.github.dergachovda.focus3tpms`
- **License:** `GPL-3.0-or-later`
- **Android SDK Targets:** `minSdk = 26` (Android 8.0), `compileSdk = 37`, `targetSdk = 37`
- **Form Factor:** Adaptive UI for phone portrait and Android car head-unit landscape, with a **standalone Wear OS** app planned after in-car validation (100% FOSS `androidx.wear.compose`, direct Bluetooth Classic SPP/RFCOMM — no `play-services-wearable` / GMS)

### UDS Mode `22` PIDs (Verified)
| Wheel | Short Name | PID | OBD Header | Name |
|-------|------------|-----|------------|------|
| Front Left | `LF` | `222813` (`0x222813`) | `726` | Front Left |
| Front Right | `RF` | `222814` (`0x222814`) | `726` | Front Right |
| Rear Right | `RR` | `222815` (`0x222815`) | `726` | Rear Right |
| Rear Left | `LR` | `222816` (`0x222816`) | `726` | Rear Left |

### Conversion Formulas (Verified)
Raw value `raw = (A * 256) + B + 22` represents `kPa * 3` (`raw / 3 = kPa`):
- **PSI (from Torque Pro CSV):** `((A * 256) + B + 22) * 0.145 / 3` (range `0–60 PSI`)
- **BAR:** `((A * 256) + B + 22) / 300` (typical range `0–4 BAR`, e.g., `raw = 660` → `220 kPa` → `2.20 BAR` / `31.9 PSI`)
- **kPa:** `((A * 256) + B + 22) / 3`
- **OBD Header:** `726` (Ford BCM — Body Control Module)
- **Custom Init / Diagnostic Commands:** None (`startDiagnostic` and `stopDiagnostic` are empty in Torque Pro CSV)

### Expected ELM327 Initialization Sequence
```text
ATZ        # Reset adapter
ATE0       # Echo off
ATL0       # Linefeeds off
ATS0       # Spaces off (optional; handle both spaced and unspaced frames)
ATSP0      # Auto protocol (or ATSP6 for ISO 15765-4 CAN 11-bit 500 kbps)
ATSH 726   # Set target ECU header (Ford BCM)
```

---

## 4. F-Droid Compliance Requirements (Day-1 Constraints)

To ensure smooth acceptance into the official F-Droid repository (`fdroid/fdroiddata`):

1. **100% FOSS Code & Dependencies**
   - Use an OSI-approved license (recommended: `GPL-3.0-or-later` or `Apache-2.0`).
   - **Zero proprietary SDKs:** No Google Play Services (GMS), no Firebase, no Crashlytics, no proprietary analytics/ads, no closed-source JARs/AARs.
   - Standard repositories only: `mavenCentral()` and `google()` (AndroidX / Compose open-source artifacts only).
2. **Clean, Reproducible Gradle Build**
   - Disable Google's encrypted dependency info block in `app/build.gradle.kts` so F-Droid's scanner does not flag it:
     ```kotlin
     android {
         dependenciesInfo {
             includeInApk = false
             includeInBundle = false
         }
     }
     ```
   - Standard Gradle wrapper (`gradle-wrapper.jar` verified against official checksum).
   - No hardcoded signing secrets in the repository.
3. **Metadata & Store Listing**
   - Use Fastlane directory structure (`fastlane/metadata/android/en-US/`):
     - `title.txt`
     - `short_description.txt`
     - `full_description.txt`
     - `images/phoneScreenshots/`
     - `changelogs/<versionCode>.txt`

---

## 5. Proposed Architecture

- **Language & UI:** Kotlin + Jetpack Compose + Material 3 (AndroidX only)
- **Layers:**
  - `transport` — Pluggable `ObdTransport` interface:
    - `BluetoothClassicTransport` (RFCOMM SPP)
    - `MockObdTransport` (built-in simulator for offline/emulator development & UI testing)
    - *(Optional later)* BLE / Wi-Fi TCP transport
  - `obd` — ELM327 AT command runner, UDS `22` request/response parser (handling single-frame and multi-frame ISO-TP responses, `NO DATA`, `STOPPED`, adapter timeouts)
  - `domain` — 4-wheel TPMS state model (`LF`, `RF`, `RR`, `LR`), BAR/PSI conversion, configurable pressure thresholds (normal / warning / low), staleness indicator
  - `logging` — Persistent local rotating OBD log store (`RotatingFileLogStore`: daily `obd-YYYY-MM-DD.log` files, `2 MB` per-file rotation, `10 MB` total cap, configurable retention pruning, and zip export via `FileProvider` with optional MAC address masking)
  - `ui` —
    - Main car-view screen: 4-wheel visual layout showing live pressure per wheel with color-coded status (portrait phone + landscape head-unit friendly)
    - Adapter picker (paired Bluetooth devices + Mock mode toggle)
    - Settings (units BAR/PSI, low/high thresholds, polling interval, custom header/PID override, and **Developer & Diagnostics** for Debug Mode raw `TX`/`RX` logging, `1d`/`7d`/`30d`/`90d` retention, MAC masking, clearing, and sharing zipped logs)
    - Debug / Raw OBD Log screen (for in-car troubleshooting and verifying real ECU frames)

---

## 6. Implementation Plan

- [x] **Step 1 — Lock Down Config & Project Metadata**
  - Imported verified Torque Pro config into [`docs/torque-pro-focus3-tpms.csv`](docs/torque-pro-focus3-tpms.csv) (header `726`, PIDs `222813`–`222816`, BAR/PSI/kPa formulas).
  - Confirmed `Focus 3 TPMS`, `io.github.dergachovda.focus3tpms`, `GPL-3.0-or-later`, `minSdk 26` / `targetSdk 37`, Bluetooth Classic (SPP/RFCOMM), and adaptive portrait + landscape UI.
- [x] **Step 2 — Scaffold Android Project**
  - Set up Gradle Kotlin DSL project (`settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml`, `app/build.gradle.kts`), `LICENSE` (GPL-3.0), `README.md`, `.gitignore` (including `.local/`), F-Droid `dependenciesInfo` config, Fastlane metadata skeleton, Gradle wrapper (`9.9.4`), adaptive icon, Compose `MainActivity`, and `Focus3TpmsConfig` + unit test.
- [x] **Step 3 — Build OBD-II Engine & Mock Simulator**
  - Implemented `domain` models (`TpmsModels.kt`), `ObdTransport`, `MockObdTransport`, `BluetoothClassicTransport`, `UdsResponseParser`, `Elm327Client`, and unit tests (`Focus3TpmsConfigTest`, `UdsResponseParserTest`, `Elm327ClientTest`).
  - Kept `domain`, `transport`, and `obd` decoupled from phone UI for future `:core-obd` extraction.
- [x] **Step 4 — Build Compose UI**
  - Implemented `TpmsUiState`, `TpmsViewModel`, adaptive portrait/landscape `CarTpmsDashboard` (4-wheel cards + top-down Focus 3 Canvas silhouette), `AdapterScreen` (paired Bluetooth devices, Android 12+ `BLUETOOTH_CONNECT`/`BLUETOOTH_SCAN` permission handling, offline Mock scenarios), `SettingsScreen`, `ObdLogScreen`, `Focus3TpmsApp` (`NavigationBar` portrait / `NavigationRail` landscape), and `TpmsViewModelTest`.
- [ ] **Step 5 — In-Car Validation & UI Polish**
  - Test on real Ford Focus 3 + OBD-II adapter; compare readings side-by-side with Torque Pro.
  - Harden edge cases (ignition off, sleeping TPMS sensors before rolling, reconnect on drop).
  - Add **"About"** menu item & screen (app version/code from `BuildConfig`, creator info, GitHub repo & GPL-3.0 license, optional IPD reference).
- [ ] **Step 6 — F-Droid Release**
  - Run F-Droid compliance checks, add screenshots & Fastlane metadata, tag `v0.1.0`, and submit RFP / Merge Request to `fdroid/fdroiddata`.
- [ ] **Step 7 — Standalone Wear OS App (`:wear`)**
  - Extract shared OBD-II / transport / domain logic into a `:core-obd` module (kept decoupled from phone UI starting in Step 3).
  - Add `:wear` module using 100% FOSS AndroidX Wear Compose (`androidx.wear.compose`), connecting directly to the OBD-II adapter over Bluetooth Classic (SPP/RFCOMM) with zero GMS (`play-services-wearable`) dependencies.
- [ ] **Step 8 — Optional Ford SYNC 1.1 AppLink Display**
  - Integrate open-source SmartDeviceLink (`sdl_java_suite`, BSD-3-Clause) to project compact 2-line 4-wheel TPMS readings from the phone onto the factory Ford Focus 3 SYNC 1.1 dash display over Bluetooth Classic.

---

## 7. Resolved Decisions

1. **Torque Pro Config:** Header `726`, PIDs `222813`–`222816`, no custom diagnostic init, formulas verified in [`docs/torque-pro-focus3-tpms.csv`](docs/torque-pro-focus3-tpms.csv).
2. **Adapter & Transport:** ELM327 / Vgate vLinker FD+ over Bluetooth Classic (SPP/RFCOMM) first, plus `MockObdTransport`.
3. **Identity & License:** `Focus 3 TPMS` (`io.github.dergachovda.focus3tpms`), `GPL-3.0-or-later`, `minSdk = 26`, `compileSdk = 37`, `targetSdk = 37`.
4. **Form Factor:** Phone portrait and Android car head-unit landscape first; standalone Wear OS app (`:wear` + `:core-obd`, direct Bluetooth Classic, no GMS) planned as Step 7 after in-car validation.
