---
id: "0025"
status: "accepted"
title: "Deduplicate Disconnect Errors, Normalize Device Model Telemetry, and Log App Lifecycle"
created: "2026-12-23T10:47:46Z"
tags: ["logging", "telemetry", "diagnostics"]
symptoms: ["duplicate ERROR log on Bluetooth disconnect", "device=motorola motorola edge 50 neo", "unexplained background polling gaps"]
verification: [".\\gradlew.bat testDebugUnitTest assembleDebug --no-daemon"]
spec_impact: "none"
---

# ADR-0025: Deduplicate Disconnect Errors, Normalize Device Model Telemetry, and Log App Lifecycle

## Context

In-car testing (`.ipd/00_raws/focus3-tpms-logs-20261222-222602-report.md`) showed three diagnostic logging gaps:
1. Mid-poll `ObdTransportException` logged an `ERROR` in `Elm327Client.readWheel()` and then a second identical `ERROR` in `TpmsViewModel` 0 ms later.
2. `Focus3TpmsApp` concatenated `"${Build.MANUFACTURER} ${Build.MODEL}"`, producing `device=motorola motorola edge 50 neo` when `Build.MODEL` already began with `Build.MANUFACTURER`.
3. Backgrounded polling pauses (Android 16 app freeze) left multi-minute gaps with no lifecycle markers in the log.

## Decision

- Removed the `ERROR` log inside `Elm327Client.readWheel()` on `ObdTransportException` so `TpmsViewModel` owns the single session-level `ERROR` entry.
- Added `AppTelemetryInfo.formatDeviceModel(manufacturer, model)` (case-insensitive prefix deduplication) and wired it into `Focus3TpmsApp`.
- Observed `Lifecycle.Event.ON_START` and `Lifecycle.Event.ON_STOP` in `Focus3TpmsApp` via `LocalLifecycleOwner.current`, logging `App foregrounded` / `App backgrounded` (`INFO`) in `TpmsViewModel`.

## Alternatives Considered

- **Suppressing `TpmsViewModel` `ERROR` log instead of `Elm327Client`** — rejected because transport loss affects the entire session, not just one wheel, and `TpmsViewModel` already owns `State: CONNECTED -> ERROR`.

## Consequences

- Exported logs contain a single `ERROR` entry per disconnect, clean device model strings, and clear foreground/background timestamps around OS-frozen gaps.

## Learnings

- Extracting `Build.MANUFACTURER`/`Build.MODEL` formatting into pure Kotlin (`AppTelemetryInfo.formatDeviceModel`) makes device-name edge cases trivially unit-testable on the JVM.
