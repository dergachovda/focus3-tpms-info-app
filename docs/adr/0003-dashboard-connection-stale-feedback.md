---
id: "0003"
status: "accepted"
title: "Dashboard Connection Status, Stale Data, and One-Tap Retry"
created: "2026-12-21T14:49:49Z"
tags: ["ui", "dashboard", "ux"]
symptoms: []
verification: ["./gradlew.bat testDebugUnitTest assembleDebug"]
spec_impact: "none"
---

# ADR-0003: Dashboard Connection Status, Stale Data, and One-Tap Retry

## Context

`CarTpmsDashboard` never displayed `state.statusMessage`, hiding connection errors behind a tiny `ERR` pill with no explanation or retry button. On disconnect or connection drop, old readings remained bright white as if live (`TpmsSnapshot.isStale` was unused in the UI), and sleeping TPMS sensors (`NO DATA`) were indistinguishable from a disconnected adapter.

## Decision

- Tracked `ConnectionTarget` (`Mock`, `Bluetooth`, `Direct`) in `TpmsViewModel` and exposed `retryLastConnection()`, `lastAdapterName`, and `canRetry` in `TpmsUiState`.
- Wired a 1-second freshness ticker in `CarTpmsDashboard` using dynamic staleness `maxOf(15_000L, pollingIntervalMillis * 3)` to dim stale/disconnected readings (`alpha = 0.45f`), show `"Asleep"` / `"No data"` under `--` when connected with a wheel error, and render `DashboardStatusStrip` for `DISCONNECTED`, `CONNECTING`, `CONNECTED` (live/stale age), and `ERROR` (inline message + one-tap Retry & Adapters).

## Alternatives Considered

- **Clearing `snapshot` on disconnect** — hides the last known tire pressures immediately; dimming stale values preserves useful context while making freshness unmistakable.

## Consequences

- Drivers see clear connection state, polling age, and actionable retry/connect controls directly on the Dashboard without navigating away.
