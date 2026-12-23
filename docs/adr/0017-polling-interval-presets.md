---
id: "0017"
status: "accepted"
title: "Update Polling Interval Presets to 3s, 5s, 10s, 15s, and 30s"
created: "2026-12-23T10:47:48Z"
tags: ["settings", "obd"]
symptoms: ["1s/2s polling increased CAN contention", "15s max clamp prevented 30s preset"]
verification: [".\\gradlew.bat testDebugUnitTest assembleDebug --no-daemon"]
spec_impact: "none"
---

# ADR-0017: Update Polling Interval Presets to 3s, 5s, 10s, 15s, and 30s

## Context

Aggressive `1s`/`2s` polling increases ELM327/CAN bus contention, while longer intervals (`10s`, `15s`, `30s`) are useful for relaxed highway driving. Previously, `TpmsSettings` defaulted to `2_000L` and `SettingsRepository`/`TpmsViewModel` clamped to `500L..15_000L`.

## Decision

- Centralized `MIN_POLLING_INTERVAL_MS = 3_000L`, `MAX_POLLING_INTERVAL_MS = 30_000L`, `DEFAULT_POLLING_INTERVAL_MS = 3_000L`, `POLLING_INTERVAL_PRESETS_MS`, and `clampPollingInterval()` on `TpmsSettings.Companion`.
- Migrated `SharedPreferencesSettingsRepository.load()` and `TpmsViewModel.setPollingInterval()` to `TpmsSettings.clampPollingInterval()`, automatically upgrading legacy `1s`/`2s` preferences to `3s`.
- Replaced the polling loop's fixed `delay()` with `withTimeoutOrNull(interval) { pollingIntervalChangedChannel.receive() }` so switching from a long interval (e.g., `30s`) to a shorter one wakes polling immediately.
- Updated `SettingsScreen` to render the 5 presets in a `FlowRow`.

## Alternatives Considered

- **Keeping `delay()` without wakeup** — rejected because lowering from `30s` to `3s` would feel unresponsive for up to 30 seconds.

## Consequences

- Default polling is `3s`, presets span `3s..30s`, and `CarTpmsDashboard` staleness (`maxOf(15_000L, pollingIntervalMillis * 3)`) scales automatically up to `90s`.

## Learnings

- Virtual-time coroutine tests in `TpmsViewModelTest` needed their `advanceTimeBy` windows adjusted from `2_200L` to `3_300L` to match the `3_000L` default.
