# Security & Privacy Policy

## Privacy Guarantee

**ReelGuard** is designed from the ground up as a **100% offline** Android application:

- **No `INTERNET` Permission:** `app/src/main/AndroidManifest.xml` intentionally omits `android.permission.INTERNET`. The Android OS enforces that no network sockets can be opened by the app.
- **No Text/Content Harvesting:** The `ReelGuardAccessibilityService` inspects only `viewIdResourceName`, `className`, bounds, scroll events, and navigation `contentDescription` labels (`Reels`, `Shorts`, `রিলস`). It never reads chat messages, text fields, passwords, or OTPs.
- **Local-Only Storage:** Usage history (90-day retention) and preferences are stored locally in Room (`reelguard_db`) and Jetpack DataStore. Manual JSON backups use Android's Storage Access Framework (`SAF`) under user control.

## Reporting a Vulnerability

If you discover a security or privacy vulnerability in ReelGuard:

1. **Do not** open a public GitHub issue with exploit details.
2. Report the issue privately to the maintainer (**Rashed Islam Rion**) via GitHub private security advisory or direct contact.
3. Include steps to reproduce, affected files/versions, and potential impact.

We will acknowledge receipt and work on a fix promptly.
