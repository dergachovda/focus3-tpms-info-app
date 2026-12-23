---
id: "0013"
status: "accepted"
title: "Adapter Power-Loss Detection, Disconnect Propagation, and Read Timeouts"
created: "2026-12-21T19:07:46Z"
tags: ["bluetooth", "transport", "reliability"]
symptoms: ["bt socket closed, read return: -1", "Broken pipe", "app stayed CONNECTED after adapter power loss"]
verification: ["./gradlew.bat testDebugUnitTest assembleDebug --no-daemon"]
spec_impact: "none"
---

# ADR-0013: Adapter Power-Loss Detection, Disconnect Propagation, and Read Timeouts

## Context

In `.ipd/00_raws/focus3-tpms-logs-20261221-183058/obd-2026-12-21.log` (`18:24:48`–`18:30:56`), cutting power to the OBD-II adapter caused `222813` to hang for 4.3 s before failing with `bt socket closed, read return: -1` (because `withTimeout` cannot cancel blocking `InputStream.read()`), and `Elm327Client.readWheel()` caught and swallowed `ObdTransportException`. Subsequent polls spammed `Broken pipe` for 6+ minutes while the UI stayed `CONNECTED` (`keepScreenOn = true`, green dot).

## Decision

- Added `ObdDisconnectedException` and `ObdTimeoutException` extending `open class ObdTransportException`.
- Hardened `BluetoothClassicTransport`: marked socket/streams `@Volatile`, added `closeQuietly()`, and enforced a coroutine watchdog that closes the socket on timeout so blocking `InputStream.read()` unblocks immediately.
- Updated `Elm327Client.readWheel()` and `readAllWheels()` to log and rethrow `ObdTransportException`, and extended the first OBD query timeout after `initialize()` to `5_000 ms` (`FIRST_OBD_COMMAND_TIMEOUT_MILLIS`).
- Updated `TpmsViewModel` to transition immediately to `ConnectionStatus.ERROR` on transport failure, clear `activeAdapterName`/`activeAdapterAddress`/`isMockMode`/`activeTransport`, and preserve `snapshot` + `canRetry = true` for one-tap Retry.

## Alternatives Considered

- **Relying solely on `ACTION_ACL_DISCONNECTED` broadcast** — useful as an optional future enhancement, but fixing socket I/O timeouts and exception propagation is required regardless so dead sockets never loop.

## Consequences

- Adapter power loss or RFCOMM drop immediately halts polling, disables `keepScreenOn`, dims the last-known wheel pressures, and offers one-tap Retry.

## Learnings

- `kotlinx.coroutines.withTimeout` cannot interrupt a blocking `java.io.InputStream.read()` on Android RFCOMM sockets; closing the `BluetoothSocket` from a timeout watchdog is required to unblock the reader thread cleanly.
