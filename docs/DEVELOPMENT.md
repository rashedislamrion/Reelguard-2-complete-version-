# Build & Development Guide

## Prerequisites
- **JDK:** 17 or higher
- **Android SDK:** Compile & Target SDK 36 (`minSdk = 26`)
- **Gradle:** Wrapper included (`./gradlew`, Gradle 9.3.1)

## Common Commands

```bash
# Run unit & Robolectric tests
./gradlew :app:testDebugUnitTest

# Run Android Lint (checks MissingTranslation for en & bn)
./gradlew :app:lintDebug

# Build Debug APK
./gradlew :app:assembleDebug

# Build Release APK (R8 minification + resource shrinking)
./gradlew :app:assembleRelease
```

## Signing Configuration
As configured in `app/build.gradle.kts`:
- **Debug builds** use `debug.keystore` (excluded from Git).
- **Release builds** use `KEYSTORE_PATH` / `my-upload-key.jks` if present via environment variables (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`), falling back to `debugConfig` locally when no upload keystore is configured.

## Localization Rules
All user-facing strings must exist in both:
- `app/src/main/res/values/strings.xml` (English)
- `app/src/main/res/values-bn/strings.xml` (Bengali)

Running `./gradlew :app:lintDebug` verifies there are no `MissingTranslation` errors.
