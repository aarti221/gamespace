# Test report — NEXOS 2.0.0-beta.10

## Source and packaging checks
- [x] beta.9 source archive opened and inspected before editing.
- [x] Existing project root, application ID (`com.nexos.app`), namespace, minSdk 26, compileSdk 35, JVM target 17 and Gradle wrapper retained.
- [x] Version set to `2.0.0-beta.10` / version code `20`.
- [x] Existing SharedPreferences keys and persisted JSON field names retained.
- [x] Centralized Android-supported device intelligence collector added.
- [x] Profile validation and interrupted-session normalization added.
- [x] Overlay foreground startup failure path hardened.
- [x] Unit tests added for recommendation decisions, profile validation and session recovery.
- [x] Documentation and GitHub Actions updated.
- [x] Final ZIP archive integrity checked after project packaging.

## Build and test execution
- [x] Standalone Kotlin compilation succeeded for the pure recommendation, diagnostics and game-automation logic sources; runtime smoke assertions passed for recommendation, game-automation fallback, unknown charging-state handling, profile validation and session recovery (this is not a substitute for the Android Gradle build).
- [ ] Gradle `clean assembleDebug assembleRelease test` completed locally.
- [ ] GitHub Actions workflow run confirmed.
- [ ] APK installation and upgrade from beta.9 tested on a physical device.

The Android build is **not verified**. The Gradle wrapper was invoked, but it could not download Gradle 8.9 because `services.gradle.org` could not be resolved (`UnknownHostException`). Android Gradle compilation, APK packaging and the JUnit test task therefore did not run. No successful GitHub Actions run is claimed.

## Automated tests added (not yet executed)
- Severe thermal status recommends Standard.
- Low-memory pressure recommends Balanced.
- Low battery while discharging recommends Balanced.
- Normal signals retain the default Balanced recommendation.
- Invalid saved profile names fall back safely.
- Session recovery retains only the newest active session.
- Malformed session rows are discarded and reversed end times are clamped.

## Physical-device QA still required
- Fresh install and in-place upgrade from beta.9, confirming library, favorites, profiles, automation opt-ins, sessions, settings and update history survive.
- Game discovery, selection, launching, start/stop and game switching.
- Per-game profile persistence and corrupted preference recovery.
- Device telemetry values compared with Android Settings/system values.
- Battery temperature and thermal status behavior across devices and API levels.
- Overlay permission granted/denied/revoked, service start/stop, Android 14+ restrictions, rotation, dragging and OEM background restrictions.
- Navigation, scrolling, accessibility, reduced motion and small/large screen layouts.

## Known limitations
- Custom user-defined profiles are not yet implemented; built-in Standard, Balanced and Performance remain available, while Extreme remains unavailable.
- Profile selection is a Nexos preference only. No CPU/GPU overclocking, kernel tuning, process killing or Android power-mode changes are performed.
- Sessions track only launches or explicit starts initiated inside Nexos; external launcher launches are not monitored.
- Storage values are measured for the app-accessible external files area (or app files fallback), not a full device-wide storage audit.
- Battery temperature depends on Android's sticky battery broadcast exposing the temperature extra.
- Thermal status is unavailable below API 29 or when the device implementation does not expose it.
- Exact game FPS, GPU utilization/frequency and CPU utilization/frequency are not fabricated and remain unavailable/not integrated.
- Release signing is optional and requires user-provided GitHub secrets; no signing keys are included.
