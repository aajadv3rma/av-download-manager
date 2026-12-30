# Contributing

Thank you for your interest in contributing to **AV Download Manager**!

## Development Setup

1. Fork and clone the repository.
2. Open the project in Android Studio (JDK 17 or 21, Android SDK 36, Build-Tools `36.0.0`).
3. Never commit `local.properties`, `signing.properties`, `.keystore`/`.jks` files, or `.apk`/`.aab` binaries.

## Before Opening a Pull Request

1. Keep changes focused and consistent with the existing Kotlin / Jetpack Compose style (`kotlin.code.style=official`).
2. Run the unit tests and make sure they pass:
   ```bash
   ./gradlew testDebugUnitTest
   ```
3. Verify the app builds cleanly:
   ```bash
   ./gradlew assembleDebug
   ```
4. Update `CHANGELOG.md` if your change introduces a user-visible feature or fix.

## Reporting Bugs & Requesting Features

- Open an issue on GitHub describing the problem, expected behavior, steps to reproduce, and your Android version / device model.
- For security issues, please follow [SECURITY.md](SECURITY.md) instead of opening a public issue.
