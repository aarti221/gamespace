# NEXOS 1.0.0 — TEST REPORT

Date: 2026-12-06

## Verification scope (honest)

Nexos 1.0.0 is **build-green** in CI. It is **NOT production-ready**. This environment has no Android SDK on device and no emulator; the GitHub Actions workflow is the compile authority. Only **clean compilation**, **artifact production**, **structural correctness**, and **static audit** are verified. On-device runtime, instrumented UI tests, real Shizuku binding, real system-installer flow, and signed-APK verification against a server-signed update are **not** verified here.

## Final build (CI, run 47681693616, commit 395b9cf, then re-run for docs)

1. **Clean Gradle build**: `gradle clean` ✓
2. **Assemble debug APK**: `gradle assembleDebug` → `app/build/outputs/apk/debug/app-debug.apk` ✓
3. **Assemble release APK**: `gradle assembleRelease` → `app/build/outputs/apk/release/app-release-unsigned.apk` ✓ (unsigned; no signing secrets in this build)
4. **Run available unit tests**: `gradle test` ✓ (no unit-test sources are present)
5. **Run available UI tests**: **not available** (no `app/src/androidTest`, no test dependencies; not run)
6. **Verify APK outputs**: debug + release APKs downloaded from CI artifacts; contain `classes*.dex`, `AndroidManifest.xml`, `resources.arsc`; non-empty; SHA-256 computed.
7. **Verify GitHub Actions**: `Nexos Android Build` green; `Clean`/`assembleDebug`/`assembleRelease`/`test`/upload all ✓; `release` job correctly skipped on non-tag.
8. **Inspect final manifest & permissions**: `SYSTEM_ALERT_WINDOW`, `REQUEST_INSTALL_PACKAGES`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `POST_NOTIFICATIONS`, `QUERY_ALL_PACKAGES`, `screenOrientation=unspecified`, `OverlayService` not-exported + `specialUse`, `FileProvider` not-exported + `grantUriPermissions`, Shizuku `<queries>` package, no signing secrets.

## Static functional audit (not on-device)

Reviewed for: application startup; navigation; game discovery; game classification; favorites; game launching; persistent settings; device information; thermal status; session tracking; Shizuku; permission handling; performance monitoring; optimization profiles; landscape dashboard; floating overlay; update verification. Plus bug classes: build errors, runtime crashes (not verifiable), broken buttons, navigation, scrolling, state restoration, permission failures, memory leaks, unnecessary background work, UI overflow, accessibility, API compatibility (minSdk 26 / compileSdk 35; version guards for API 28/30/34 APIs).

## Bugs found and fixed in this milestone

1. **Session persistence wipe**: `sessions` initialized `emptyList()` + `LaunchedEffect` re-persisted empty; `loadSessions` unused. Fixed: restore `sessions` + `activeSession` from `nexos_sessions`.
2. **Stale honesty strings**: version showed `Nexos 0.2.0`; `Signed update manager`/`Session history` showed `Not integrated yet` though implemented. Fixed for 1.0.0.
3. **CI**: added `gradle clean` + `gradle test`; kept artifact publishing.

## Known limitations / NOT verified

See `README.md` §Known limitations. Highlights:
- No update server configured; no signing secrets; release APK **unsigned**.
- Shizuku detection only; no privileged ops executed; no real FPS/GPU/CPU-util sampling; no synthetic boosts.
- On-device runtime + instrumented UI tests + actual overlay/installer + Shizuku + signed-update verification require a device/emulator and a real signed update; not performed.
- Android-version-specific runtime behaviors guarded but not emulated.

## Conclusion

Nexos 1.0.0 is **buildable, tested at the compilation level, and honest**. Features are reported **complete only when implemented and verified (compiled + inspected)**; runtime-unverified areas are explicitly marked. **Not production-ready.**
