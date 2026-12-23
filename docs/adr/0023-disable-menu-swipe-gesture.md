---
id: "0023"
status: "accepted"
title: "Disable Swipe-to-Open Navigation Drawer (Icon Only)"
created: "2026-12-23T10:47:47Z"
tags: ["ui", "navigation"]
symptoms: ["accidental edge swipe opened navigation drawer on dashboard"]
verification: [".\\gradlew.bat testDebugUnitTest assembleDebug --no-daemon"]
spec_impact: "none"
---

# ADR-0023: Disable Swipe-to-Open Navigation Drawer (Icon Only)

## Context

`ModalNavigationDrawer` had `gesturesEnabled = state.activeTab == AppTab.DASHBOARD || drawerState.isOpen`, allowing accidental edge swipes on the dashboard to open the drawer and conflict with system edge-back gestures.

## Decision

- Set `gesturesEnabled = drawerState.isOpen` on `ModalNavigationDrawer` in `Focus3TpmsApp`, disabling swipe-to-open across all screens while preserving scrim-tap and swipe-to-close dismissal once the drawer is open.

## Alternatives Considered

- **Setting `gesturesEnabled = false` unconditionally** — rejected because Material 3 `ModalNavigationDrawer` also disables scrim-tap dismissal when `gesturesEnabled` is `false`.

## Consequences

- The navigation menu opens exclusively via the top-bar menu icon (or programmatic back-to-menu per ADR-0015) and still dismisses cleanly via scrim tap, swipe-to-close, or Back.

## Learnings

- Binding `gesturesEnabled = drawerState.isOpen` is the standard Material 3 pattern for icon-only drawer opening with intact scrim dismissal.
