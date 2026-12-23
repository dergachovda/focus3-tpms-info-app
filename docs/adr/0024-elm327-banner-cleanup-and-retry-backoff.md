---
id: "0024"
status: "accepted"
title: "Clean Echoed ATZ Banner and Tune Transient CAN Retry Backoff"
created: "2026-12-23T10:01:27Z"
tags: ["obd", "reliability"]
symptoms: ["banner=\"ATZ   ELM327 v1.5\"", "CAN ERROR retry failed 62ms later"]
verification: [".\\gradlew.bat testDebugUnitTest assembleDebug --no-daemon"]
spec_impact: "none"
---

# ADR-0024: Clean Echoed ATZ Banner and Tune Transient CAN Retry Backoff

## Context

In-car testing (`.ipd/00_raws/focus3-tpms-logs-20261222-222602-report.md` and `obd-2026-12-22.log`) surfaced two issues in `Elm327Client`:

1. `ATZ` is sent before `ATE0` (echo off), so the adapter echoes `ATZ   ELM327 v1.5`. `Elm327Client.initialize()` returned the raw `ATZ` response verbatim, causing `ATZ   ELM327 v1.5` to appear in `TpmsViewModel` (`statusMessage = "Connected • ..."` and `State: CONNECTING -> CONNECTED | banner="..."`).
2. At `22:14:32.734`, `LR` (`222816`) received `CAN ERROR`, retried `62 ms` later (`DEFAULT_TRANSIENT_RETRY_DELAY_MILLIS = 60L`), and hit `CAN ERROR` again `34 ms` later. A slightly longer retry delay gives transient CAN bus bursts more time to clear within the same poll.

## Decision

- Added `Elm327Client.cleanAdapterBanner(raw: String): String` and `Elm327Client.DEFAULT_ADAPTER_BANNER = "ELM327"`:
  - `Elm327Client.initialize()` still logs the raw `ATZ` `RX` response for wire diagnostics, then returns `cleanAdapterBanner(rawAdapterId)`.
  - `cleanAdapterBanner` replaces ISO control characters with spaces, collapses repeated whitespace, strips an optional leading standalone `ATZ` token (case-insensitive), and falls back to `"ELM327"` if the cleaned string is empty.
  - Simplified `TpmsViewModel` to use the cleaned `adapterBanner` directly without redundant newline/trim cleanup.
- Increased `Elm327Client.DEFAULT_TRANSIENT_RETRY_DELAY_MILLIS` from `60L` to `150L` while keeping `DEFAULT_MAX_TRANSIENT_RETRIES = 1` so worst-case poll latency remains bounded.

## Alternatives Considered

- **Sending `ATE0` before `ATZ`** — rejected because `ATZ` resets the ELM327 back to default echo-on state anyway.
- **Increasing `DEFAULT_MAX_TRANSIENT_RETRIES` or using a larger backoff (e.g., `300 ms+`)** — rejected to keep worst-case poll cycle latency bounded and preserve existing virtual-time test margins.

## Consequences

- UI status and `CONNECTED` state telemetry now display clean adapter banners (e.g., `ELM327 v1.5`) while raw `RX` logs still preserve the exact bytes received from the adapter.
- Transient `CAN ERROR` retries wait `150 ms` before re-querying, giving CAN bus contention more time to settle without changing `DEFAULT_MAX_TRANSIENT_RETRIES`.

## Learnings

- Keep raw `ATZ` `RX` logging intact while normalizing only the returned banner value so protocol debugging is never blinded.
