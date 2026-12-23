---
id: "0018"
status: "accepted"
title: "Clean App Exit Action and Guaranteed OBD Disconnect on Close"
created: "2026-12-23T10:47:48Z"
tags: ["ui", "lifecycle"]
symptoms: ["no explicit Exit action in drawer", "onCleared did not disconnect activeTransport"]
verification: [".\\gradlew.bat testDebugUnitTest assembleDebug --no-daemon"]
spec_impact: "none"
---

# ADR-0018: Clean App Exit Action and Guaranteed OBD Disconnect on Close

## Context

Users had no explicit way to exit the app while guaranteeing the Bluetooth SPP OBD-II socket was closed and final diagnostic logs were flushed, and `TpmsViewModel.onCleared()` did not disconnect `activeTransport`.

## Decision

- Added `TpmsViewModel.shutdownForExit()`: cancels polling, disconnects `activeTransport`, logs `State: ... -> DISCONNECTED | reason=exit` (if connected/connecting) and `App exiting`, closes and joins `logWriterJob` (bounded by `SHUTDOWN_TIMEOUT_MILLIS = 1_000L`).
- Added an `if (!isActive) throw CancellationException("Session cancelled", e)` guard in `startSessionInternal`'s `catch (e: Exception)` so closing a socket during `disconnect()` or `shutdownForExit()` never logs a spurious `ERROR`.
- Updated `TpmsViewModel.onCleared()` to disconnect any remaining `activeTransport` on `CoroutineScope(SupervisorJob() + ioDispatcher)`.
- Added an **Exit** `NavigationDrawerItem` at the bottom of `ModalDrawerSheet` in `Focus3TpmsApp` that closes the drawer, awaits `shutdownForExit()`, and calls `findActivity()?.finishAndRemoveTask()`.

## Alternatives Considered

- **Showing a confirmation dialog on Exit** — rejected in favor of immediate clean disconnect + `finishAndRemoveTask()` for one-tap in-car ergonomics.

## Consequences

- Tapping **Exit** cleanly releases the ELM327 Bluetooth socket, flushes final logs, and removes the task from Recents; system-driven destruction also releases the socket via `onCleared()`.

## Learnings

- Guarding `if (!isActive)` in the transport `catch` block is essential whenever `disconnect()` closes an underlying `BluetoothSocket` while a `read()` is in flight.
