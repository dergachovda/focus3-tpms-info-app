---
id: "0006"
status: "accepted"
title: "SharedPreferences Settings Persistence and Unit-Aware Validation"
created: "2026-12-21T14:33:12Z"
tags: []
symptoms: []
verification: []
spec_impact: "none"
---

# ADR-0006: SharedPreferences Settings Persistence and Unit-Aware Validation

## Context

`TpmsSettings` (pressure unit, polling interval, pressure thresholds, OBD header, and protocol command) previously lived only in `TpmsViewModel` memory and reset on app restart. Additionally, `SettingsScreen` always displayed and parsed thresholds in `BAR` regardless of the selected `PressureUnit`, silently ignored invalid threshold inputs without inline error feedback, lacked save/reset confirmation, and had no `imePadding()` for landscape soft keyboards.

## Decision

- Introduced `SettingsRepository` (`app/src/main/java/io/github/dergachovda/focus3tpms/data/SettingsRepository.kt`) with `InMemorySettingsRepository` (default for pure-JVM unit tests) and `SharedPreferencesSettingsRepository` (wired via `ViewModelProvider.Factory` in `Focus3TpmsApp.kt`). Threshold `Double` values are persisted as strings to avoid `Float` precision loss and validated on load.
- Kept canonical threshold storage in `BAR` (`PressureThresholds`), adding `PressureUnit.fromBar(Double)` and `PressureUnit.toBar(Double)` (`1 BAR = 100 kPa = 14.5 PSI`, matching `Focus3TpmsConfig`) for unit-aware display and conversion in `SettingsScreen`.
- Added `resetDefaults()` and `saveObdConfigAndReconnect(header, protocolCommand)` to `TpmsViewModel`.
- Updated `SettingsScreen.kt` with decimal-comma normalization, inline `isError` / `supportingText` validation, `SnackbarHost` confirmations, "Reset to Defaults", conditional "Save & Reconnect" when connected and OBD config changed, and `.imePadding()` on the scrollable `Column`.

## Alternatives Considered

- **AndroidX DataStore (Proto/Preferences)** — rejected to keep the dependency graph minimal and 100% FOSS without adding extra Gradle dependencies for a small flat settings model.
- **Storing thresholds in the currently selected unit** — rejected because switching units would require migrating stored values and risk cumulative rounding drift.

## Consequences

- All user settings persist across app restarts while `TpmsViewModelTest` remains pure JVM without Robolectric or Android `Context`.
- Upcoming settings flags (`PLAN-0001`, `PLAN-0002`, `PLAN-0004`) can be added directly to `TpmsSettings` and `SharedPreferencesSettingsRepository`.

## Learnings

- In `TpmsViewModelTest`, `connectMock()` uses `MockObdTransport` with `responseDelayMillis = 40L`, so `runTest` must advance virtual time (`advanceTimeBy(1_000L); runCurrent()`) and always `disconnect()` in a `finally` block to avoid leaving the infinite polling coroutine active on `testDispatcher`.
