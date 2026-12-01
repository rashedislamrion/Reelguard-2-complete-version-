# Changelog

All notable changes to **ReelGuard** will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [1.0.0] - 2026-12-01

### Added
- **Offline Short-Video Detection:** Accessibility-based detection for Facebook, Facebook Lite, Instagram, Instagram Lite, TikTok, TikTok Lite, TikTok (Trill), and optional YouTube Shorts (`ReelDetectors.kt`, `SwipeGate.kt`).
- **Dynamic-Island Counter Pill:** Non-touchable floating overlay (`DynamicIslandPillView.kt`) showing live count/time progress with Mint (<70%), Amber (70–99%), and Red (100%) zones, customizable scale, opacity, vertical offset, and debug mode.
- **Anti-Impulse Block Screen:** Full-screen overlay (`BlockOverlayContent.kt`) with 15-second cooling countdown, 3-question escalating math challenge with custom keypad, Focus Points redemption, Message Mode (Chat Pass), and Go Home action.
- **Local Persistence & Backup:** Room database (`ReelGuardDatabase.kt`) with 90-day history, DataStore preferences (`SettingsRepository.kt`), and local JSON export/import via SAF.
- **Theming & Localization:** System / Dark / Light / AMOLED themes, 6 accent palettes with WCAG contrast-checked `onPrimary` (`Theme.kt`, `Color.kt`), and English (`en`) / Bengali (`bn`) localization.
- **Test Suite:** Unit and Robolectric tests covering `LimitEngine`, `ReelDetectors`, `SwipeGate`, `MathChallengeGenerator`, `SheetCropTest`, `ThemePaletteTest`, and `ThemeResolutionTest`.

### Fixed
- **Social Icons Alignment:** Measured exact pixel crop bounds on `social_icons_sheet.jpeg` and rewrote `AppGroupIcon` (`AppIcons.kt`) for crisp, centered, white-edge-free rendering across Home, Stats, and Settings.
- **Theme & Accent Propagation:** Connected `paletteFor(themeMode, accentPalette, systemDark)` as the single source of truth across Compose screens, `enableEdgeToEdge()` system bars, switches, sliders, and the accessibility overlay service.
- **Service Safety Audit:** Added `::isInitialized` guards, `try/catch` safety wrappers around `onAccessibilityEvent`, `hidePill()`, and `hideBlockOverlay()`, and increased bottom scroll padding on Settings.
