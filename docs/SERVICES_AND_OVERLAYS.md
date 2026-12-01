# Accessibility Service & Overlay System

## Accessibility Service (`ReelGuardAccessibilityService.kt`)

Configured via `res/xml/accessibility_service_config.xml`:
- **Event Types:** `typeWindowStateChanged`, `typeWindowContentChanged`, `typeViewScrolled`, `typeWindowsChanged`
- **Flags:** `flagReportViewIds`, `flagRetrieveInteractiveWindows`, `flagIncludeNotImportantViews`
- **Monitored Packages:** `com.facebook.katana`, `com.facebook.lite`, `com.instagram.android`, `com.instagram.lite`, `com.zhiliaoapp.musically`, `com.zhiliaoapp.musically.go`, `com.ss.android.ugc.trill`, `com.google.android.youtube`

### Safety Guarantees
- `onAccessibilityEvent` checks `::repository.isInitialized` and `::overlayController.isInitialized` before acting.
- The entire event handler is wrapped in `try/catch` to prevent service crashes from malformed accessibility trees.
- `screenReceiver` and `cleanupEverything()` also guard `::repository.isInitialized`.
- Resolves `SYSTEM` theme night mode dynamically via `resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK`.

## Overlay System (`OverlayController.kt`)

Manages two `WindowManager` overlays (`TYPE_APPLICATION_OVERLAY` via `SYSTEM_ALERT_WINDOW`):

1. **Dynamic-Island Pill (`DynamicIslandPillView.kt`):**
   - Non-touchable (`FLAG_NOT_FOCUSABLE | FLAG_NOT_TOUCHABLE | FLAG_LAYOUT_IN_SCREEN`).
   - Displays current reel/time progress and optional Debug Mode rule info.
   - Ring color reflects `ThresholdColorZone` (`MINT` using current accent, `AMBER` at >=70%, `RED` at 100%).
2. **Block Overlay (`BlockOverlayContent.kt`):**
   - Full-screen ComposeView overlay shown when the daily budget is reached.
   - Provides 15s cooling countdown, 3-question math unlock with custom keypad, Focus Points redemption, Message Mode (Chat Pass), and Go Home action.
- Both `hidePill()` and `hideBlockOverlay()` are wrapped in `try/catch` and cleaned up on `onUnbind`/`onDestroy`.

## Foreground Service & Boot Recovery
- `ProtectionForegroundService.kt` (`foregroundServiceType="specialUse"`) and `NotificationHelper.kt` maintain persistent protection status and dispatch 50% / 80% / 100% budget alerts.
- `BootCompletedReceiver.kt` listens for `BOOT_COMPLETED` and `MY_PACKAGE_REPLACED` to restore protection state.
