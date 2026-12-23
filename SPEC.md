# Focus 3 TPMS Info App — Specification

**Repository:** `focus3-tpms-info-app`
**Target Distribution:** F-Droid (100% Free & Open Source)
**Status:** `v1.0.0rc2` release candidate prepared on `develop` — in-car polish & UX fixes (ADRs 0015, 0017, 0018, 0023–0025), centralized `application.properties` config & CI release signing configured
**Contributor & Release Workflows:** See [AGENTS.md](AGENTS.md) for branching, release versioning, CI/release automation, and contributor/agent guardrails.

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
   - Licensed under `GPL-3.0-or-later` (`LICENSE`).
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
   - F-Droid tracks stable `vX.Y.Z` tags (`^v[0-9]+\.[0-9]+\.[0-9]+$`) from `main` with monotonically increasing `versionCode` and matching `changelogs/<versionCode>.txt`, ignoring pre-release tags (see [AGENTS.md](AGENTS.md) for full branching and versioning rules).

---

## 5. Architecture

- **Language & UI:** Kotlin + Jetpack Compose + Material 3 (AndroidX only)
- **Layers:**
  - `transport` — Pluggable `ObdTransport` interface:
    - `BluetoothClassicTransport` (RFCOMM SPP)
    - `MockObdTransport` (built-in simulator for offline/emulator development & UI testing)
    - *(Optional later)* BLE / Wi-Fi TCP transport
  - `obd` — ELM327 AT command runner, UDS `22` request/response parser (handling single-frame and multi-frame ISO-TP responses, `NO DATA`, `STOPPED`, adapter timeouts)
  - `domain` — 4-wheel TPMS state model (`LF`, `RF`, `RR`, `LR`), `PressureUnit` conversions (`BAR`, `PSI`, `kPa`), canonical BAR `PressureThresholds` (normal / warning / low / high), dynamic staleness (`maxOf(15_000L, pollingIntervalMillis * 3)`), and monotonic `ObdLogEntry` IDs
  - `data` — `SettingsRepository` (`SharedPreferencesSettingsRepository` in production, `InMemorySettingsRepository` in pure-JVM tests) persisting user settings, unit-aware thresholds, and remembered last adapter metadata
  - `logging` — Persistent local rotating OBD log store (`RotatingFileLogStore`: daily `obd-YYYY-MM-DD.log` files, `2 MB` per-file rotation, `10 MB` total cap, configurable retention pruning, and `.zip` export via `FileProvider` with optional MAC address masking)
  - `ui` —
    - **Navigation & Theme:** `ModalNavigationDrawer` + `TopAppBar` with system `BackHandler` returning to Dashboard, `#000000` dark launch theme, and Focus 3 dark slate/cyan Material 3 palette
    - **Dashboard (`CarTpmsDashboard`):** `BoxWithConstraints` adaptive layout (portrait phone + landscape head-unit) with axle-aligned `LF`/`RF`/`LR`/`RR` tabular readouts, non-color status icons, `keepScreenOnWhenConnected`, 1-second freshness ticker with stale dimming & `"Asleep"`/`"No data"` status, and bottom `DashboardStatusStrip` with one-tap Retry / Adapters
    - **Adapter Picker (`AdapterScreen`):** top `ConnectionStatusCard` (`CONNECTING`, `CONNECTED`, `ERROR`), Paired Bluetooth OBD-II Adapters prioritized first (Bluetooth-off handling, "Pair New", remembered last adapter & opt-in launch auto-connect), and Offline Mock Simulator below
    - **Settings (`SettingsScreen`):** persisted units (`BAR`/`PSI`/`kPa`), polling interval, unit-aware threshold validation & Reset to Defaults, Keep Screen On, Auto-connect last adapter, custom OBD header & ELM327 protocol command override (with Save & Reconnect), and **Developer & Diagnostics** (Debug Mode raw `TX`/`RX` logging, `1d`/`7d`/`30d`/`90d` retention, MAC masking, clearing, and `.zip` export)
    - **OBD Log (`ObdLogScreen`):** monotonic log IDs, smart Follow/Pause auto-scroll, direction filter chips (`ALL`/`TX`/`RX`/`ERR`), Copy, and `SelectionContainer`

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
  - Implemented `TpmsUiState`, `TpmsViewModel`, adaptive portrait/landscape `CarTpmsDashboard` (4-wheel cards + top-down Focus 3 Canvas silhouette), `AdapterScreen` (paired Bluetooth devices, Android 12+ `BLUETOOTH_CONNECT`/`BLUETOOTH_SCAN` permission handling, offline Mock scenarios), `SettingsScreen`, `ObdLogScreen`, `Focus3TpmsApp` (`ModalNavigationDrawer` + `TopAppBar` + `BoxWithConstraints` adaptive portrait/landscape dashboard), and `TpmsViewModelTest`.
- [x] **Step 4.5 — Pre-Validation UI, Persistence, Logging & Release Workflow Polish**
  - Implemented persistent rotating local OBD file logging & `.zip` export (`ADR-0001`), adaptive axle-aligned dashboard & keep-screen-on (`ADR-0002`), live freshness / stale / asleep sensor feedback & one-tap retry (`ADR-0003`), Bluetooth-first adapter picker & opt-in quick reconnect (`ADR-0004`), system Back navigation & dark slate/cyan palette (`ADR-0005`), `SharedPreferences` settings persistence & unit-aware validation (`ADR-0006`), smart-follow OBD log with filters & copy (`ADR-0007`), and standardized release workflow & agent runbooks (`ADR-0008`, `ADR-0009`).
- [ ] **Step 5 — In-Car Validation & UI Polish**
  - Test on real Ford Focus 3 + OBD-II adapter; compare readings side-by-side with Torque Pro.
  - Harden edge cases (ignition off, sleeping TPMS sensors before rolling, reconnect on drop).
  - Add **"About"** menu item & screen (app version/code from `BuildConfig`, creator info, GitHub repo & GPL-3.0 license, optional IPD reference).
- [ ] **Step 6 — F-Droid Release**
  - Run F-Droid compliance checks, add screenshots & Fastlane metadata, cut stable release `v0.1.0` (per [AGENTS.md](AGENTS.md)), and submit RFP / Merge Request to `fdroid/fdroiddata`.
- [ ] **Step 7 — Standalone Wear OS App (`:wear`)**
  - Extract shared OBD-II / transport / domain logic into a `:core-obd` module (kept decoupled from phone UI starting in Step 3).
  - Add `:wear` module using 100% FOSS AndroidX Wear Compose (`androidx.wear.compose`), connecting directly to the OBD-II adapter over Bluetooth Classic (SPP/RFCOMM) with zero GMS (`play-services-wearable`) dependencies.
- [ ] **Step 8 — Optional Ford SYNC 1.1 AppLink Display**
  - Integrate open-source SmartDeviceLink (`sdl_java_suite`, BSD-3-Clause) to project compact 2-line 4-wheel TPMS readings from the phone onto the factory Ford Focus 3 SYNC 1.1 dash display over Bluetooth Classic.

---

## 7. Architecture Decision Records

Accepted architecture, product, and workflow decisions (`ADR-0001`–`ADR-0014`) are recorded in [`docs/adr/index.md`](docs/adr/index.md). Active contributor guardrails, Git branching, release versioning, and runbooks live in [`AGENTS.md`](AGENTS.md).
