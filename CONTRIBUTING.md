# Contributing to ReelGuard

Thank you for your interest in contributing to **ReelGuard**! ReelGuard is an offline-first Android digital wellbeing application built with Kotlin and Jetpack Compose.

## Core Principles

Before submitting any contribution, please keep these strict architectural rules in mind:

1. **Zero Network / Offline-First:** Never add `android.permission.INTERNET`, analytics SDKs, crash reporters, or network calls.
2. **Privacy-Preserving Detection:** `ReelDetectors.kt` and `NodeSnapshotBuilder.kt` must never read user messages, text inputs, comments, or passwords. Detection relies solely on view IDs, class names, scroll events, bounds, and navigation `contentDescription` keywords.
3. **Bilingual Support:** Any new user-facing string must be added to both `app/src/main/res/values/strings.xml` (English) and `app/src/main/res/values-bn/strings.xml` (Bengali) so `MissingTranslation` lint checks continue to pass.
4. **Test Coverage:** Preserve existing tests and add unit/Robolectric tests for new domain, detector, or UI logic.

## Development Setup

1. Clone the repository:
   ```bash
   git clone https://github.com/rashedislamrion/Reelguard-2-complete-version-.git
   cd Reelguard-2-complete-version-
   ```
2. Open the project in Android Studio (JDK 17+, Android SDK 36).
3. Run verification checks before opening a pull request:
   ```bash
   ./gradlew :app:testDebugUnitTest
   ./gradlew :app:lintDebug
   ./gradlew :app:assembleDebug
   ```

## Pull Request Process

1. Fork the repository and create a feature branch (`feat/your-feature` or `fix/your-fix`).
2. Keep commits focused and follow [Conventional Commits](https://www.conventionalcommits.org/) (e.g., `fix: ...`, `feat: ...`, `docs: ...`, `test: ...`).
3. Ensure all unit tests and lint checks pass locally.
4. Describe what changed, why, and how it was verified.
