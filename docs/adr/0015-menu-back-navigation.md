---
id: "0015"
status: "accepted"
title: "Return to Navigation Drawer on Back from Menu-Opened Screens"
created: "2026-12-23T10:47:47Z"
tags: ["ui", "navigation"]
symptoms: ["Back from Settings/Adapter/OBD Log jumped to dashboard with drawer closed"]
verification: [".\\gradlew.bat testDebugUnitTest assembleDebug --no-daemon"]
spec_impact: "none"
---

# ADR-0015: Return to Navigation Drawer on Back from Menu-Opened Screens

## Context

Users opening `Adapter`, `OBD Log`, or `Settings` from the navigation drawer were returned directly to the dashboard with the drawer closed on Back, forcing them to reopen the menu to visit another item.

## Decision

- Added `openedFromMenu: Boolean` to `TpmsUiState`, set via `TpmsViewModel.selectTab(tab, fromMenu)` and cleared in `navigateBackToDashboard()` and on `CONNECTED` transitions.
- Wired `BackHandler` and the `TopAppBar` back button in `Focus3TpmsApp` through `navigateBack()`, reopening `drawerState` when `openedFromMenu` was `true` while keeping direct dashboard shortcuts (`onOpenAdapterPicker`) returning straight to the dashboard.

## Alternatives Considered

- **Always reopening the drawer on Back from any secondary screen** — rejected because tapping the connection pill (`onOpenAdapterPicker`) on the dashboard did not originate from the menu.

## Consequences

- Multi-screen menu navigation flows naturally: Back returns to the drawer, and a second Back closes the drawer to reveal the dashboard.

## Learnings

- Clearing `openedFromMenu` when an active connection succeeds ensures the user lands cleanly on the live dashboard without a stale drawer reopening later.
