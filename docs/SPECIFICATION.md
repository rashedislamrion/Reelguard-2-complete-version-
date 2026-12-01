# Product & Technical Specification

## Product Identity
- **Name:** ReelGuard
- **Application ID:** `com.aistudio.reelguard.kxmpzq`
- **Namespace:** `com.example`
- **Version:** `1.0` (`versionCode = 1`)
- **Supported Locales:** English (`en`), Bengali (`bn`)

## Platform Requirements
- **Minimum SDK:** Android 8.0 (API 26)
- **Compile / Target SDK:** Android 16 (API 36)
- **Orientation:** Portrait (`android:screenOrientation="portrait"` on `MainActivity`)

## Core Functional Requirements
1. **Short-Video Monitoring:** Detect active short-video feeds in Facebook, Facebook Lite, Instagram, Instagram Lite, TikTok, TikTok Lite, TikTok (Trill), and optionally YouTube Shorts.
2. **Budget Modes (`LimitMode`):**
   - `REEL_COUNT`: Limits total reels/shorts watched per day (default: 30).
   - `TIME_ONLY`: Limits total minutes spent in short-video feeds per day (default: 30 minutes).
   - `BOTH`: Enforces whichever limit is reached first, with optional per-app overrides.
3. **Real-Time Awareness:** Floating Dynamic-Island pill showing live progress and color zone transitions (Mint `<70%`, Amber `70–99%`, Red `100%`), plus milestone notifications at 50%, 80%, and 100%.
4. **Limit Intervention:** Full-screen non-dismissible block overlay offering:
   - 15-second cooling countdown + 3 escalating math challenges (`EASY`, `MEDIUM`, `HARD`).
   - Focus Points redemption (`10 pts` for extra reels/minutes).
   - Message Mode (Chat Pass) to temporarily pause reels enforcement when chatting.
   - Go Home button to exit the monitored app.
5. **Offline Persistence & Backup:** 90-day daily/per-app usage retention in Room and local JSON export/import via Android Storage Access Framework (`SAF`).
