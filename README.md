# ReelGuard

**রিলস নিয়ন্ত্রণে, জীবন নিয়ন্ত্রণে — Control your reels, control your life.**

![Platform](https://img.shields.io/badge/Platform-Android-3DDC84?style=flat-square&logo=android&logoColor=white)
![Language](https://img.shields.io/badge/Language-Kotlin%202.2-7F52FF?style=flat-square&logo=kotlin&logoColor=white)
![UI](https://img.shields.io/badge/UI-Jetpack%20Compose%20%2B%20Material%203-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white)
![MinSDK](https://img.shields.io/badge/Min%20SDK-26%20(Android%208.0)-informational?style=flat-square)
![TargetSDK](https://img.shields.io/badge/Target%20SDK-36-informational?style=flat-square)
![Offline](https://img.shields.io/badge/Network-100%25%20Offline%20(No%20INTERNET%20Permission)-success?style=flat-square)
![License](https://img.shields.io/badge/License-MIT-blue?style=flat-square)

---

## 1. Project Overview

**ReelGuard** is an offline-first, privacy-first native Android digital wellbeing application built with Kotlin and Jetpack Compose. It helps users track, limit, and mindfully break short-video doom-scrolling habits across major social media platforms—without user accounts, cloud servers, analytics, or the `android.permission.INTERNET` permission.

---

## 2. Problem Statement

Short-form vertical video feeds (Reels, Shorts, TikTok) are engineered around frictionless infinite scrolling, making it easy to lose hours unintentionally. Existing screen-time tools often:
- Require cloud accounts, subscriptions, or network telemetry.
- Block an entire social app (breaking access to direct messages and essential communication).
- Offer weak interventions that can be dismissed in a single tap.

---

## 3. Project Vision

Provide a **strictly offline**, transparent, and friction-aware intervention tool that:
- Tracks short-video consumption accurately without reading private messages, comments, or passwords.
- Keeps users aware in real time via an unobtrusive floating counter pill.
- Enforces mindful pauses (cooling timer + escalating math challenge + Focus Points) while preserving access to legitimate messaging via Message Mode.

---

## 4. Features & Implementation Status

### Implemented Features
- **100% Offline & Zero Telemetry:** `AndroidManifest.xml` declares no `INTERNET` permission. All data stays on-device.
- **Privacy-Preserving Reel Detection (`ReelDetectors.kt` & `SwipeGate.kt`):** Detects short-video feeds using view IDs, class names, screen bounds, scroll events, and navigation `contentDescription` labels (`Reels`, `Shorts`, `রিলস`), with swipe deduplication.
- **Flexible Daily Budgets (`LimitEngine.kt`):** Supports `REEL_COUNT`, `TIME_ONLY`, and `BOTH` limit modes, plus optional per-app overrides and configurable daily reset time.
- **Dynamic-Island Counter Pill (`DynamicIslandPillView.kt`):** Non-touchable floating overlay displaying live usage (`12 / 30` or time remaining) with color zones: Mint (`<70%`), Amber (`70–99%`), and Red (`100%`). Customizable scale, opacity, vertical offset, and Debug Mode.
- **Anti-Impulse Block Screen (`BlockOverlayContent.kt`):**
  - 15-second cooling countdown.
  - 3 escalating math challenges (`MathChallengeGenerator.kt`) with a custom built-in numeric keypad.
  - **Focus Points** redemption (`10 pts = +N reels/minutes`, earned via daily discipline & 3-day streaks).
  - **Message Mode (Chat Pass)** to temporarily pause counting/blocking for chatting inside monitored apps.
  - **Go Home** action returning immediately to the launcher.
- **90-Day Local Analytics (`StatsScreen.kt` & `ReelGuardDatabase.kt`):** Daily history, per-app breakdown, and streak tracking stored in Room.
- **Local Backup & Restore:** JSON export/import of settings and 90-day history via Android Storage Access Framework (`SAF`).
- **Theming & Bilingual UI:** System / Dark / Light / AMOLED Black themes, 6 accent palettes (`Mint`, `Sky`, `Violet`, `Amber`, `Rose`, `Lime`) with WCAG contrast-checked `onPrimary`, and Bengali (`bn`) / English (`en`) localization.
- **Android 13+ & OEM Guidance:** Built-in onboarding and setup guides for Restricted Settings, Display Over Other Apps, and OEM battery optimization (Xiaomi, Samsung, Oppo, Vivo, Huawei, Infinix).

### Partially Implemented / Environment-Dependent
- **OEM-Specific App Signature Coverage:** View IDs and layout heuristics in `ReelDetectors.kt` are tuned for current Facebook, Instagram, TikTok, and YouTube builds; future upstream social app UI updates may require adding updated view-ID fragments (aided by built-in **Debug Mode**).

### Planned Features
- Additional unit and UI instrumentation test coverage for Compose screens.
- Optional scheduled focus windows / quiet hours.
- Additional regional language packs beyond English and Bengali.

---

## 5. Architecture Overview

ReelGuard follows a clean layered Android architecture:

- **`detector/`** — Accessibility node snapshot extraction (`NodeSnapshotBuilder.kt`) and per-app scoring/rule matching (`ReelDetectors.kt`).
- **`domain/`** — Pure Kotlin models (`Models.kt`), app registry (`AppConfig.kt`), budget evaluation (`LimitEngine.kt`), and math challenge generation (`MathChallengeGenerator.kt`).
- **`data/`** — Local persistence via Room (`ReelGuardDatabase.kt`, `ReelGuardRepository.kt`) and Jetpack DataStore (`SettingsRepository.kt`).
- **`service/`** — `ReelGuardAccessibilityService.kt`, `SwipeGate.kt`, `OverlayController.kt`, `DynamicIslandPillView.kt`, `BlockOverlayContent.kt`, `ProtectionForegroundService.kt`, `NotificationHelper.kt`, and `BootCompletedReceiver.kt`.
- **`ui/`** — Jetpack Compose screens (`HomeScreen.kt`, `StatsScreen.kt`, `SettingsScreen.kt`, `OnboardingScreen.kt`, `PrivacyScreen.kt`), `MainActivity.kt`, `MainViewModel.kt`, `AppIcons.kt`, and `theme/`.

---

## 6. Core Application Workflow

```text
AccessibilityEvent
  → ReelGuardAccessibilityService
    → ReelDetectors (scores view IDs / bounds / nav labels)
      → SwipeGate (filters duplicate scroll events)
        → ReelGuardRepository (persists count & seconds in Room)
          → LimitEngine (evaluates budget & color zone)
            → OverlayController (updates Dynamic-Island Pill or shows Block Overlay)
```

---

## 7. Tech Stack

| Layer | Technology |
|---|---|
| **Language** | Kotlin 2.2.10 |
| **UI** | Jetpack Compose + Material 3 (`composeBom` 2024.09.00) |
| **Database** | Room 2.7.0 (KSP) |
| **Preferences** | Jetpack DataStore Preferences 1.1.7 |
| **Background & Overlays** | `AccessibilityService`, `ForegroundService` (`specialUse`), `WindowManager` |
| **Build System** | Gradle 9.3.1, Android Gradle Plugin 9.1.1, Version Catalog (`libs.versions.toml`) |
| **Testing** | JUnit 4.13.2, Robolectric 4.16.1, Kotlinx Coroutines Test |

---

## 8. Project Directory Structure

```text
.
├── app/
│   ├── build.gradle.kts
│   ├── proguard-rules.pro
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── java/com/example/
│       │   │   ├── MainActivity.kt
│       │   │   ├── ReelGuardApp.kt
│       │   │   ├── data/
│       │   │   ├── detector/
│       │   │   ├── domain/
│       │   │   ├── service/
│       │   │   └── ui/
│       │   └── res/
│       ├── test/java/com/example/
│       └── androidTest/java/com/example/
├── docs/
├── gradle/
│   ├── libs.versions.toml
│   └── wrapper/
├── public/assets/aistudio/
├── build.gradle.kts
├── settings.gradle.kts
├── gradle.properties
├── gradlew
└── README.md
```

---

## 9. Supported Applications

| App Group | Package Name | Default State |
|---|---|---|
| **Facebook** | `com.facebook.katana` | Enabled |
| **Facebook Lite** | `com.facebook.lite` | Enabled |
| **Instagram** | `com.instagram.android` | Enabled |
| **Instagram Lite** | `com.instagram.lite` | Enabled |
| **TikTok** | `com.zhiliaoapp.musically` | Enabled |
| **TikTok Lite** | `com.zhiliaoapp.musically.go` | Enabled |
| **TikTok (Trill)** | `com.ss.android.ugc.trill` | Enabled |
| **YouTube Shorts** | `com.google.android.youtube` | Optional (Disabled by default) |

---

## 10. Privacy & Security Architecture

- **No `INTERNET` Permission:** Network access is impossible at the OS level.
- **No Content Reading:** Accessibility flags inspect structural metadata (`viewIdResourceName`, `className`, bounds) only—never user-typed text, chat messages, OTPs, or passwords.
- **Zero Trackers:** No analytics, ad SDKs, or remote crash reporting.
- See [SECURITY.md](SECURITY.md) and [docs/STORAGE_AND_PRIVACY.md](docs/STORAGE_AND_PRIVACY.md) for full details.

---

## 11. Permissions Explanation

| Permission / Capability | Why It Is Needed |
|---|---|
| `BIND_ACCESSIBILITY_SERVICE` | Detects short-video screens and scroll transitions locally. |
| `SYSTEM_ALERT_WINDOW` | Draws the Dynamic-Island counter pill and full-screen Block Overlay. |
| `POST_NOTIFICATIONS` | Shows foreground protection status and 50% / 80% / 100% budget alerts. |
| `FOREGROUND_SERVICE` / `SPECIAL_USE` | Keeps local protection reliable in the background. |
| `RECEIVE_BOOT_COMPLETED` | Re-initializes protection state after device reboot or app update. |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Prevents aggressive OEM battery savers from killing the service. |

---

## 12. Installation & Permission Setup

1. Install the APK via Android Studio or ADB:
   ```bash
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```
2. **Android 13+ Restricted Settings (for sideloaded APKs):**
   - Open **Settings → Accessibility → ReelGuard** (tap **OK** on the Restricted setting dialog).
   - Open **Settings → Apps → ReelGuard → ⋮ (top-right) → Allow restricted settings**.
   - Return to **Settings → Accessibility → ReelGuard** and enable **Use ReelGuard**.
3. Grant **Display over other apps** and **Notifications** permissions during onboarding.
4. Set Battery usage to **Unrestricted** (and enable **Autostart** on Xiaomi/Oppo/Vivo/Samsung devices if applicable).

---

## 13. Build Instructions

```bash
# Clone the repository
git clone https://github.com/rashedislamrion/Reelguard-2-complete-version-.git
cd Reelguard-2-complete-version-

# Build Debug APK
./gradlew :app:assembleDebug

# Build Release APK (R8 minification + resource shrinking)
./gradlew :app:assembleRelease
```

- Debug APK output: `app/build/outputs/apk/debug/app-debug.apk`
- Release APK output: `app/build/outputs/apk/release/app-release.apk`

---

## 14. Testing & Lint Instructions

```bash
# Run all unit & Robolectric tests
./gradlew :app:testDebugUnitTest

# Run Android Lint (including MissingTranslation checks)
./gradlew :app:lintDebug
```

Test suites live in `app/src/test/java/com/example/` and cover `LimitEngineTest`, `DetectorTest`, `SwipeGateTest`, `MathChallengeGeneratorTest`, `SheetCropTest`, `ThemePaletteTest`, `ThemeResolutionTest`, and `ExampleRobolectricTest`.

---

## 15. Screenshots & Design References

UI design references used during development are preserved in `public/assets/aistudio/` (including `DESIGN_0f01ba3a.md` and reference screens). Live device screenshots are not embedded here to avoid unverified or stale assets.

---

## 16. Roadmap

- Expand Compose UI instrumentation tests (`androidTest`).
- Add scheduled focus windows / quiet hours.
- Continue refining per-app detector signatures as upstream social apps update.

---

## 17. Documentation

Detailed technical documentation is available in [`docs/`](docs/):
- [Product & Technical Specification](docs/SPECIFICATION.md)
- [Application Architecture & Core Workflow](docs/ARCHITECTURE.md)
- [Screen Inventory & Design Tokens](docs/UI_AND_DESIGN.md)
- [Database, Storage & Privacy Model](docs/STORAGE_AND_PRIVACY.md)
- [Accessibility Service & Overlay System](docs/SERVICES_AND_OVERLAYS.md)
- [Build & Development Guide](docs/DEVELOPMENT.md)

---

## 18. Contribution Guidelines

Contributions are welcome! Please read [CONTRIBUTING.md](CONTRIBUTING.md) and [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md) before submitting a pull request.

---

## 19. License

This project is licensed under the **MIT License** — see [LICENSE](LICENSE) for details.

---

## 20. Developer Information

**Rashed Islam Rion**
- GitHub: [@rashedislamrion](https://github.com/rashedislamrion)
- Repository: [Reelguard-2-complete-version-](https://github.com/rashedislamrion/Reelguard-2-complete-version-.git)
