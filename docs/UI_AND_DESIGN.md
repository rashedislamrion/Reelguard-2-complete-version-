# Screen Inventory & Design Tokens

## Screen Inventory

| Screen | File | Purpose |
|---|---|---|
| **Onboarding** | `ui/OnboardingScreen.kt` | Guides new users through Accessibility Service, Display Over Other Apps, Notifications, and OEM Battery Optimization setup. |
| **Home** | `ui/HomeScreen.kt` | Displays daily progress ring, big count indicator, quick limit plan chips (`10`, `20`, `30`, `50`), protection toggle, streak/points summary, and per-app breakdown with `AppGroupIcon`. |
| **Stats** | `ui/StatsScreen.kt` | Shows 7-day / 90-day usage trends, days-under-limit summary, and per-app consumption breakdown. |
| **Settings** | `ui/SettingsScreen.kt` | Configures monitored apps, limit modes, detection sensitivity (`AUTO`, `STRICT`, `AGGRESSIVE`), Theme Mode (`SYSTEM`, `DARK`, `LIGHT`, `AMOLED`), 6 accent palettes, Dynamic-Island pill customization, math reward/difficulty, language (`en`, `bn`), Debug Mode, and JSON backup/restore. |
| **Privacy** | `ui/PrivacyScreen.kt` | Explains the offline-first architecture, `AndroidManifest.xml` omission of `INTERNET`, and what Accessibility metadata is/is not read. |

## Design Tokens

### Theme Modes (`Theme.kt` & `Color.kt`)
All UI surfaces resolve through `paletteFor(themeMode, accentPalette, systemDark)`:

| Theme Mode | Background | Card Surface | Card Border | Primary Text |
|---|---|---|---|---|
| **LIGHT** | `#FFFFFF` | `#FFFFFF` | `#E6E6E6` | `#111111` |
| **DARK** | `#0F0F10` | `#1A1A1C` | `#2A2A2D` | `#F1F1F1` |
| **AMOLED** | `#000000` | `#121212` | `#2A2A2D` | `#F1F1F1` |
| **SYSTEM** | Follows `isSystemInDarkTheme()` | — | — | — |

### Accent Palettes (`Models.kt` & `Color.kt`)
- **Mint** (`0xFF2EE6A6`), **Sky** (`0xFF7BD0FF`), **Violet** (`0xFFC084FC`), **Amber** (`0xFFFFB955`), **Rose** (`0xFFFF85A1`), **Lime** (`0xFFA3E635`).
- `accentFor(palette, isDark)` selects darker, higher-contrast tones in Light mode and vibrant tones in Dark/AMOLED modes.
- `onPrimaryFor(accent)` computes WCAG contrast (`>= 4.5:1`) to pick `#FFFFFF` or `#111111` for text/icons on primary-colored chips, switches, sliders, nav pills, and buttons.

### Typography (`Type.kt` & `res/font/`)
- `Space Grotesk` (`space_grotesk.ttf`) for display and headline metrics.
- `Hanken Grotesk` (`hanken_grotesk.ttf`) for titles and body copy.
- `Noto Sans Bengali` (`noto_sans_bengali.ttf`) for crisp Bengali script rendering.

### Social App Icons (`AppIcons.kt`)
- Rendered from `res/drawable-nodpi/social_icons_sheet.jpeg` (665 × 300 px) using measured 1 px-inset square crops (`50 × 50` px per icon) in `AppGroupIcon` (`36.dp` standard size, `12.dp` spacing).
