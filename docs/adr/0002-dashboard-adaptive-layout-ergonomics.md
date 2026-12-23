---
id: "0002"
status: "accepted"
title: "Adaptive Dashboard Layout, Axle Alignment, and Keep-Screen-On"
created: "2026-12-21T14:40:57Z"
tags: ["ui", "dashboard", "in-car"]
symptoms: []
verification: ["./gradlew.bat testDebugUnitTest assembleDebug"]
spec_impact: "none"
---

# ADR-0002: Adaptive Dashboard Layout, Axle Alignment, and Keep-Screen-On

## Context

`CarTpmsDashboard` used hardcoded `.height(340.dp)` and symmetric `.padding(vertical = 58.dp)`, causing vertical clipping on landscape phones/head units, misaligning front pressure readouts above the front axle, rendering small non-tabular numerals (`24.sp`), using a undersized `ConnectionDotPill` touch target, and letting the screen dim/lock while driving.

## Decision

- Replaced fixed dimensions in `CarTpmsDashboard.kt` with `BoxWithConstraints` to scale the car graphic (`0.46f` aspect ratio) dynamically and reserve space for the top bar and bottom status strip.
- Added proportional axle-aligned `AxleAlignedWheelColumn` (`0.33f` front / `0.71f` rear), adaptive `28.sp`–`42.sp` `tnum` numerals, `LF`/`RF`/`LR`/`RR` labels, higher-contrast `--`/unit/wheel colors, non-color status icons (`Warning`/`Error`/`ArrowUpward`), and `>= 48.dp` `ConnectionDotPill` touch target.
- Added `keepScreenOnWhenConnected: Boolean = true` to `TpmsSettings` (persisted via `SharedPreferencesSettingsRepository`, toggleable in `SettingsScreen`) and wired `LocalView.current.keepScreenOn` via `DisposableEffect`.

## Alternatives Considered

- **Separate `isLandscape` composable branch** — `BoxWithConstraints` handles portrait phones, landscape phones, split-screen, and compact car head units uniformly without duplicating layout trees.

## Consequences

- Dashboard scales cleanly across all form factors without clipping, digits stay aligned without horizontal jitter, and the screen stays awake while monitoring.
