---
id: "0004"
status: "accepted"
title: "Adapter Picker UX, Bluetooth-Off Handling, and Quick Reconnect"
created: "2026-12-21T14:52:54Z"
tags: ["ui", "bluetooth", "adapter"]
symptoms: []
verification: ["./gradlew.bat testDebugUnitTest assembleDebug"]
spec_impact: "none"
---

# ADR-0004: Adapter Picker UX, Bluetooth-Off Handling, and Quick Reconnect

## Context

In `AdapterScreen.kt`, the Offline Mock Simulator card sat above real paired Bluetooth OBD-II adapters, the `Disconnect` button lived inside the Mock card, connecting showed no spinner or error banner, and Bluetooth-OFF was indistinguishable from "no paired devices". There was also no remembered last adapter for quick reconnect.

## Decision

- Reordered `AdapterScreen.kt` to show a top `ConnectionStatusCard` (`CONNECTING`, `CONNECTED`, `ERROR`) with Disconnect/Cancel/Retry, **Paired Bluetooth OBD-II Adapters** first, and **Offline Mock Simulator** below using `FlowRow` chips.
- Added explicit `BluetoothState` (`NO_PERMISSION`, `BLUETOOTH_OFF` with "Open Bluetooth Settings", `NO_PAIRED_DEVICES`, `READY`) and a "Pair New" header action.
- Persisted `lastAdapterAddress`, `lastAdapterName`, and opt-in `autoConnectLastAdapter` (default `false`) in `SharedPreferencesSettingsRepository`, prioritized remembered + likely OBD adapters in sorting, and wired one-shot launch auto-connect in `Focus3TpmsApp.kt`.

## Alternatives Considered

- **Auto-connect enabled by default** — could surprise users or fail loudly when away from the car; opt-in keeps cold launches calm while still remembering the last adapter.

## Consequences

- Connecting to a real ELM327 / vLinker adapter is faster, clearer, and resilient to disabled Bluetooth or repeated taps.
