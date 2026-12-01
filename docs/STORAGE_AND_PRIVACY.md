# Database, Storage & Privacy Model

## Room Database (`ReelGuardDatabase.kt`)

- **Database Name:** `reelguard_db` (version 1, `exportSchema = false`)
- **Retention:** Up to 90 days of rolling history (`observeLast90Days()`, `pruneDailyOlderThan()`, `pruneAppDailyOlderThan()`).

### Tables
1. **`daily_usage` (`DailyUsageEntity`):**
   - Primary key: `dayKey` (`String`, e.g., `YYYY-MM-DD` respecting configured reset time).
   - Fields: `totalReels`, `totalSeconds`, `extensionsUsed`, `chatPassesUsed`, `limitSnapshotReels`, `limitSnapshotMinutes`, `updatedAtMillis`.
2. **`app_daily_usage` (`AppDailyUsageEntity`):**
   - Composite primary key: `(dayKey, packageName)`.
   - Fields: `reelsCount`, `secondsSpent`.

## Preferences (`SettingsRepository.kt`)

Stored locally via **Jetpack DataStore Preferences**:
- Onboarding state, protection toggle, limit mode, detection mode, daily reel/time limits, per-app overrides, reset hour/minute.
- Enabled package set, notification thresholds (50%, 80%, 100%), nudge cadence.
- Dynamic-Island pill scale, opacity, vertical offset, visibility, and Debug Mode.
- Math challenge difficulty/reward, Focus Points balance, theme mode, accent palette, and app language (`AUTO`, `BENGALI`, `ENGLISH`).

## Local JSON Backup & Restore

- Uses Android's Storage Access Framework (`SAF`) so users can export and import a local JSON snapshot of their settings and 90-day usage history without cloud storage or network permissions.

## Privacy Model

- **Zero Network Access:** `app/src/main/AndroidManifest.xml` omits `android.permission.INTERNET`.
- **Accessibility Boundaries:** `ReelGuardAccessibilityService` inspects only `viewIdResourceName`, `className`, layout bounds, scroll events, and navigation `contentDescription` labels (`Reels`, `Shorts`, `রিলস`).
- **No Sensitive Capture:** Never reads typed text, chat messages, comments, passwords, or OTPs.
