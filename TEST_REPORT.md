# Test report — NEXOS 2.0.0-beta.11

## Beta.11 source and compatibility checks
- [x] Inspected the complete beta.10 ZIP project before editing.
- [x] Preserved package/application ID `com.nexos.app`, namespace, minSdk 26, compile/target SDK 35, Android Gradle Plugin 8.7.3, Kotlin 2.0.21, Gradle wrapper 8.9 and JVM target 17.
- [x] Version set to `2.0.0-beta.11` / version code `21`.
- [x] Existing SharedPreferences keys and session JSON keys retained; new session fields are optional and additive.
- [x] Existing library, Shizuku status, update manager, overlay service, dashboard and navigation source retained.
- [x] Added local analytics calculations, persisted recommendation dismissal, and start/end session device markers.
- [x] Pure Kotlin analytics/recommendation sources compiled with `kotlinc`; focused runtime smoke assertions passed (subset check, not Android app compilation).
- [x] GitHub Actions workflow YAML parsed successfully; this is syntax validation, not a hosted workflow run.
- [x] ZIP integrity checked after packaging; all project files are present.

## Beta.11 automated tests added (not yet executed by JUnit)
- Time-range overlap clips session duration to the requested window.
- Active session duration uses the supplied current time.
- Per-game aggregation calculates totals, counts and average duration.
- Profile usage counts only recorded non-empty profile names.
- Battery delta is unavailable unless both start and end readings exist.
- Recommendation dismissal identity remains stable within the same battery category and changes when the evidence category changes.

## Beta.11 build and test execution
- [ ] Android Kotlin/Compose compilation confirmed.
- [ ] `testDebugUnitTest` completed.
- [ ] `lintDebug` completed.
- [ ] Debug APK assembled.
- [ ] Release APK assembled.
- [ ] GitHub Actions run confirmed.
- [ ] Fresh install and beta.10 in-place upgrade tested on a physical device.

The Android build and JUnit execution are **not verified** in this environment. Running `./gradlew --no-daemon testDebugUnitTest lintDebug assembleDebug` failed before Gradle startup because the wrapper could not resolve `services.gradle.org` (`UnknownHostException`) while downloading Gradle 8.9. Android Gradle compilation, APK packaging, lint and JUnit execution therefore did not run. No successful APK build or hosted CI run is claimed.

## Beta.11 physical-device QA still required
- Upgrade from beta.10; verify library, game profiles, session history, favorites, settings and update history.
- Confirm older session JSON loads with null profile/battery/thermal markers.
- Start, switch and stop tracked sessions; verify boundary marker capture and active-session recovery.
- Compare analytics totals with manually calculated intervals, including sessions spanning midnight and the rolling 7-day boundary.
- Verify dismissed recommendations remain hidden across process death and reappear when evidence changes.
- Verify battery and thermal readings on multiple OEM/API combinations.
- Check accessibility, scrolling, small displays, landscape navigation and reduced-motion behavior.
- Re-test overlay permission granted/denied/revoked and foreground-service lifecycle.

## Beta.11 known limitations
- Session tracking includes only sessions started inside NEXOS; games launched externally are not observed.
- Battery and thermal session analytics are start/end samples only. They do not show continuous drain curves or thermal history graphs.
- Battery percentage deltas are coarse and may be affected by charging, idle time or Android reporting granularity; they are not attributed exclusively to gameplay.
- Thermal readings are Android status categories, not measured surface or battery temperatures.
- Exact FPS, GPU utilization/frequency and CPU utilization/frequency remain unavailable and are not fabricated.
- Profiles remain NEXOS preferences; no hardware overclock, kernel tuning, thermal override or protected system-setting changes occur.
- Existing custom profile authoring remains outside this milestone; the current selectable built-in profiles are preserved.
- No personal data is uploaded; analytics are calculated locally from existing session records.

---

# Previous milestone verification record — NEXOS 2.0.0-beta.10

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
