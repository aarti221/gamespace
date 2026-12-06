# NEXOS 2.0.0-beta.1 — Test Report

Date: 2026-12-06

## Verification status
- Source archive inspection: completed.
- Beta version metadata: set to versionName `2.0.0-beta.1`, versionCode `11`.
- Static source edits: completed; basic delimiter balance checked separately.
- Gradle build: **not verified**. `./gradlew clean assembleDebug assembleRelease test --no-daemon` was attempted, but downloading Gradle 8.9 failed with `UnknownHostException: services.gradle.org`.
- Device runtime / UI / overlay / Shizuku / installer tests: not performed.

## Beta scope
- Updated deep-indigo, cyan and violet palette.
- Animated launch reveal; reduced-motion preference shortens the intro.
- Beta preview status panel in Settings.
- Existing 1.0.0 feature modules retained.

## Important limitations
- In-app beta release feed is not configured; the Settings panel explicitly says updates are not available yet.
- This source ZIP is not a verified APK and must pass GitHub Actions before distribution.
- Keep the same application signing certificate for upgrade compatibility. Do not publish signing secrets in the repository.
