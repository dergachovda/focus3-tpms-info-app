---
id: "0012"
status: "accepted"
title: "Transient CAN Error Retry, Command Pacing, and Wheel Reading Hold"
created: "2026-12-21T19:05:25Z"
tags: ["obd", "reliability", "dashboard"]
symptoms: ["CAN ERROR", "periodic 1-2 wheel pressure dropouts"]
verification: ["./gradlew.bat testDebugUnitTest assembleDebug --no-daemon"]
spec_impact: "none"
---

# ADR-0012: Transient CAN Error Retry, Command Pacing, and Wheel Reading Hold

## Context

In-car testing (`.ipd/00_raws/focus3-tpms-logs-20261221-183058/obd-2026-12-21.log`) showed ~20 intermittent `CAN ERROR` frames across ~90 poll cycles when polling `222813`–`222816` back-to-back with 0 ms spacing. Because `Elm327Client.readWheel()` did not retry transient bus errors and `TpmsViewModel` immediately overwrote `snapshot`, 1–2 wheel values periodically disappeared for an entire polling interval.

## Decision

- Classified transient bus/adapter errors (`CAN ERROR`, `BUS BUSY`, `STOPPED`, `BUFFER FULL`, `DATA ERROR`, `FB ERROR`) via `UdsResponseParser.isTransientError()`, keeping `NO DATA` and UDS `7F` responses non-transient.
- Added `25 ms` inter-command pacing between wheel PIDs in `Elm327Client.readAllWheels()` and 1 quick retry (`60 ms` delay) on transient errors in `Elm327Client.readWheel()`.
- Added a session-scoped transient reading hold in `TpmsViewModel` (`MAX_TRANSIENT_HOLD_POLLS = 2`) that retains the previous valid `WheelReading` (with its original `timestampMillis`) across up to 2 consecutive failed polls before transitioning to `NO_DATA` / error, and only advances `TpmsSnapshot.updatedAtMillis` when at least one wheel returns valid data.

## Alternatives Considered

- **Retrying `NO DATA` as well** — rejected because sleeping TPMS sensors legitimately return `NO DATA` before rolling, and retrying every wheel would add unnecessary bus latency.
- **Unbounded UI hold without expiry** — rejected because sustained sensor or bus loss must surface as `NO_DATA` / stale rather than masking real failures indefinitely.

## Consequences

- Brief single-poll `CAN ERROR` glitches no longer cause flickering `--` values on the dashboard, while genuine sustained sensor loss still surfaces after 3 consecutive failed polls.
- Pure-JVM `TpmsViewModelTest` sessions using `StandardTestDispatcher` must advance virtual time past the `75 ms` inter-command pacing (`advanceTimeBy(200L)`) for the first poll to complete.

## Learnings

- Virtual-time coroutine tests that previously relied on `runCurrent()` for 0 ms mock polls need `advanceTimeBy` once `Elm327Client` introduces `delay(interCommandDelayMillis)`.
