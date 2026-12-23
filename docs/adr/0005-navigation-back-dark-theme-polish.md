---
id: "0005"
status: "accepted"
title: "Back Navigation, Dark Launch Theme, and Focus 3 Dark Palette"
created: "2026-12-21T14:40:56Z"
tags: ["ui", "navigation", "theme"]
symptoms: []
verification: ["./gradlew.bat testDebugUnitTest assembleDebug"]
spec_impact: "none"
---

# ADR-0005: Back Navigation, Dark Launch Theme, and Focus 3 Dark Palette

## Context

Pressing Android's system Back button on sub-screens (`Adapter`, `OBD Log`, `Settings`) or while the navigation drawer was open exited the app instead of returning to the Dashboard. `themes.xml` used `Theme.Material.Light.NoActionBar` causing a bright white launch flash at night, and `Theme.kt` only defined 4 dark tokens, leaving Material 3 surfaces/cards with default purple-tinted containers.

## Decision

- Added `BackHandler` in `Focus3TpmsApp.kt` to close `ModalNavigationDrawer` first if open, otherwise navigate back to `AppTab.DASHBOARD`.
- Restricted `ModalNavigationDrawer` `gesturesEnabled` to `DASHBOARD` (or while open) so edge-swipe back gestures work cleanly on sub-screens, and truncated the drawer header subtitle (`maxLines = 1`, `TextOverflow.Ellipsis`).
- Switched `app/src/main/res/values/themes.xml` to `android:Theme.Material.NoActionBar` with `#000000` `windowBackground`, `statusBarColor`, and `navigationBarColor`.
- Completed `DarkColors` in `Theme.kt` with a cohesive Focus 3 dark slate/cyan Material 3 palette.

## Alternatives Considered

- **NavHost / Navigation-Compose dependency** — unnecessary complexity and extra dependency for a 4-tab drawer app; `BackHandler` over `AppTab` state keeps navigation zero-dependency and directly testable.

## Consequences

- Nighttime launches have zero white flash, system Back behaves predictably, and all cards/dialogs/drawers share a unified slate/cyan dark theme.
