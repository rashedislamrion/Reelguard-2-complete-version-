# Application Architecture & Core Detection Workflow

## Layered Architecture

ReelGuard separates responsibilities across five primary packages under `app/src/main/java/com/example/`:

| Package | Responsibility | Key Files |
|---|---|---|
| `detector/` | Accessibility node extraction & per-app rule scoring | `NodeSnapshotBuilder.kt`, `ReelDetectors.kt` |
| `domain/` | Pure business logic, config registry, limit engine, math challenges | `Models.kt`, `AppConfig.kt`, `LimitEngine.kt`, `MathChallengeGenerator.kt` |
| `data/` | Room database, DAO, DataStore preferences, repository | `ReelGuardDatabase.kt`, `ReelGuardRepository.kt`, `SettingsRepository.kt` |
| `service/` | Accessibility service, swipe deduplication, overlays, notifications | `ReelGuardAccessibilityService.kt`, `SwipeGate.kt`, `OverlayController.kt`, `DynamicIslandPillView.kt`, `BlockOverlayContent.kt`, `ProtectionForegroundService.kt`, `NotificationHelper.kt`, `BootCompletedReceiver.kt` |
| `ui/` | Jetpack Compose UI, ViewModel, icon sheet renderer, theming | `MainActivity.kt`, `MainViewModel.kt`, `HomeScreen.kt`, `StatsScreen.kt`, `SettingsScreen.kt`, `OnboardingScreen.kt`, `PrivacyScreen.kt`, `AppIcons.kt`, `theme/` |

## Core Detection Workflow

```text
AccessibilityEvent
  → ReelGuardAccessibilityService
    → ReelDetectors
      → SwipeGate
        → ReelGuardRepository
          → LimitEngine
            → OverlayController
```

### Step-by-Step Execution
1. **`AccessibilityEvent`:** Android dispatches `TYPE_WINDOW_STATE_CHANGED`, `TYPE_WINDOW_CONTENT_CHANGED`, `TYPE_VIEW_SCROLLED`, or `TYPE_WINDOWS_CHANGED` for the monitored package names declared in `res/xml/accessibility_service_config.xml`.
2. **`ReelGuardAccessibilityService`:** Guards initialization (`::repository.isInitialized`, `::overlayController.isInitialized`), wraps processing in `try/catch`, and builds a lightweight `NodeSnapshot` via `NodeSnapshotBuilder`.
3. **`ReelDetectors`:** Evaluates package-specific view-ID fragments, excluded chat view IDs, layout bounds, and navigation `contentDescription` labels to determine whether the user is actively viewing a short-video feed.
4. **`SwipeGate`:** Filters noisy/repeated scroll events so a single reel swipe is counted once rather than multiple times per animation.
5. **`ReelGuardRepository`:** Persists incremented reel counts and elapsed seconds in `ReelGuardDatabase` (`daily_usage` and `app_daily_usage` tables).
6. **`LimitEngine`:** Evaluates current usage against global or per-app budgets (`REEL_COUNT`, `TIME_ONLY`, `BOTH`) and determines the threshold zone (`MINT`, `AMBER`, `RED`) and block state.
7. **`OverlayController`:** Updates `DynamicIslandPillView` with the current progress/color zone, or displays `BlockOverlayContent` if the daily budget is exhausted (and Message Mode / temporary unlock is not active).
