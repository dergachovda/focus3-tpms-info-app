---
id: "0007"
status: "accepted"
title: "Monotonic OBD Log IDs, Smart Follow Scroll, and Copy Support"
created: "2026-12-21T14:40:56Z"
tags: ["ui", "logging", "diagnostics"]
symptoms: []
verification: ["./gradlew.bat testDebugUnitTest assembleDebug"]
spec_impact: "none"
---

# ADR-0007: Monotonic OBD Log IDs, Smart Follow Scroll, and Copy Support

## Context

`ObdLogScreen` keyed auto-scroll on `LaunchedEffect(logs.size)`, which stopped scrolling once the 200-entry rolling cap was reached and snapped users back to the bottom while reading older frames. `SimpleDateFormat` was also allocated per row on every recomposition, and there was no Copy or direction filter support.

## Decision

- Added monotonic `id: Long = 0L` to `ObdLogEntry` (`TpmsModels.kt`), assigned by `TpmsViewModel.appendLog` via `nextLogId++`, and keyed `LazyColumn` items by `entry.id`.
- Replaced `logs.size` tracking with `LaunchedEffect(filteredLogs.lastOrNull()?.id, isFollowing)` paired with `snapshotFlow` scroll-state detection to automatically pause follow when the user scrolls up, plus an explicit Follow/Pause toggle.
- Added direction filter chips (`ALL`, `TX`, `RX`, `ERR`), a Copy button, `SelectionContainer`, and a shared `DateTimeFormatter` (`java.time.Instant.ofEpochMilli`).

## Alternatives Considered

- **Unbounded in-memory log list** — risks memory growth on long drives; monotonic IDs preserve the bounded 200-entry buffer while fixing scroll tracking.

## Consequences

- Live log tailing works indefinitely past 200 entries without interrupting manual frame inspection, and raw OBD frames can be filtered and copied in one tap.
