---
id: "0014"
status: "accepted"
title: "App Telemetry Logging, Lifecycle State Transitions, and Chronological Log Ordering"
created: "2026-12-21T19:10:22Z"
tags: ["logging", "telemetry", "diagnostics"]
symptoms: ["missing app version/settings/state telemetry in logs", "out-of-order log lines on disk"]
verification: ["./gradlew.bat testDebugUnitTest assembleDebug --no-daemon"]
spec_impact: "none"
---

# ADR-0014: App Telemetry Logging, Lifecycle State Transitions, and Chronological Log Ordering

## Context

In `.ipd/00_raws/focus3-tpms-logs-20261221-183058/obd-2026-12-21.log`, exported logs lacked app version/build info, Android/device context, active settings, and connection lifecycle transitions (`CONNECTING` -> `CONNECTED` -> `ERROR`/`DISCONNECTED`). In addition, `TpmsViewModel.appendLog()` launched a separate concurrent `Dispatchers.IO` coroutine per entry, causing lines to hit disk out of chronological order.

## Decision

- Added pure-Kotlin `AppTelemetryInfo` populated from `BuildConfig` (`VERSION_NAME`, `VERSION_CODE`, `BUILD_TYPE`) and `android.os.Build` (`VERSION.RELEASE`, `SDK_INT`, manufacturer/model) in `Focus3TpmsApp.kt`.
- Replaced per-entry coroutine launches in `TpmsViewModel.appendLog()` with an unbounded `Channel<PendingLogWrite>` drained sequentially by a single coroutine after initial retention pruning.
- Emitted structured `INFO` telemetry entries (persisted even when Debug Mode is off) for app startup, loaded settings, settings mutations, `State: OLD -> NEW` lifecycle transitions (with trigger, adapter, banner, and session summary counters), first valid readings, and wheel unavailability/recovery.
- Added an `INFO` filter chip to `ObdLogScreen.kt`.

## Alternatives Considered

- **Mutex inside `RotatingFileLogStore.write()` without a channel** — prevents file corruption, but concurrent coroutine scheduling still allows later entries to acquire the mutex before earlier ones. A single FIFO `Channel` guarantees strict emission order.

## Consequences

- Every exported log archive now includes full local app/device/settings context and strictly chronological events, while remaining 100% FOSS and offline-only.

## Learnings

- Launching `viewModelScope.launch(ioDispatcher)` per log line does not preserve order even when `RotatingFileLogStore` is internally synchronized; ordering must be enforced at the producer/queue boundary.
