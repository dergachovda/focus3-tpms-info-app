---
id: "0001"
status: "accepted"
title: "Debug Mode and Rotating Local OBD File Logging"
created: "2026-12-21T14:56:30Z"
tags: ["logging", "diagnostics", "dev-menu"]
symptoms: []
verification: ["./gradlew.bat testDebugUnitTest assembleDebug"]
spec_impact: "minor"
---

# ADR-0001: Debug Mode and Rotating Local OBD File Logging

## Context

`ObdLogScreen` previously kept only an in-memory buffer of the last 200 `ObdLogEntry` items, which was lost on restart and too small for diagnosing real Ford Focus 3 in-car OBD-II/UDS `22` frame issues.

## Decision

- Added `LocalLogStore`, `NoOpLocalLogStore` (default for pure-JVM tests), and `RotatingFileLogStore` writing daily `obd-YYYY-MM-DD.log` files in app-private `filesDir/obd_logs/` with `2 MB` per-file rolling (`obd-YYYY-MM-DD.<seq>.log`), `10 MB` total disk cap, and configurable retention pruning (`1d`/`7d`/`30d`/`90d`, default `7d`).
- Added Regular (`INFO`/`ERROR`) vs. Debug (`TX`/`RX`/`INFO`/`ERROR`) mode toggle, MAC address masking toggle (default `true`), stored log stats, Clear Stored Logs, and user-initiated `.zip` export via `FileProvider` (`Intent.ACTION_SEND`, pre-addressed to `dergachovda@gmail.com`) in `SettingsScreen`.
- Documented persistent rotating local logging in `SPEC.md`.

## Alternatives Considered

- **External storage / SAF folder picker** — adds permissions and user friction; app-private storage + `FileProvider` `.zip` export requires zero storage permissions and stays 100% FOSS.

## Consequences

- Full in-car OBD-II sessions survive app restarts and can be shared on demand for troubleshooting without any background telemetry or proprietary SDKs.
