# 2.0.0-beta.13 — AURA FLOAT

- Added a centralized `FloatingWindowManager` for reusable system-overlay windows.
- Added the AURA FLOAT launcher, performance HUD and seven mini-app windows.
- Added drag, resize, minimize/restore, close, focus/front ordering and boundary clamping.
- Added persisted window positions and local Quick Notes storage.
- Added safe calculator parsing with operator precedence and division-by-zero handling.
- Added shared performance telemetry with explicit unavailable states for unsupported FPS/CPU/GPU measurements.
- Added Device Info using Android memory, storage, battery and build APIs.
- Added active Android media-session controls through an optional notification-listener integration.
- Added Timer persistence and background-safe elapsed-time calculation.
- Added Quick Tools for flashlight, brightness, screenshot and screen recording with Android permission/consent flows.
- Added AURA settings for auto-open, opacity, glow/motion preferences and refresh interval.
- Added beta.13 unit-test coverage for calculator, window clamping and timer math.
- Updated version to `2.0.0-beta.13` / version code `23`.

# Changelog

## 2.0.0-beta.5 — Advanced Gaming Intelligence
- Added Insights screen with recorded daily, rolling seven-day and completed-session totals.
- Added top games ranking from locally recorded completed sessions.
- Added device health snapshot for Android-reported battery, available RAM and thermal status.
- Added informational recommendations based on reported thermal, battery and low-memory signals.
- Added explicit limitations: tracked sessions are not complete device usage; no FPS/GPU measurement or automatic system tuning is claimed.

## 2.0.0-beta.4 — Gaming Overlay & Floating HUD
- Improved floating HUD with draggable positioning.
- Compact handle expands into a telemetry panel.
- Session timer refreshes every second while monitoring is enabled.
- Added a shortcut to Android display settings; it opens the system settings page and does not silently change global display values.
- Kept battery, thermal, profile and telemetry labels explicit.
- Overlay still requires the user's Android draw-over-other-apps permission.

## 2.0.0-beta.2 — Command Center Preview
- Futuristic gaming command-center preview and telemetry layout.
- Beta channel status notice.


## 2.0.0-beta.6 — Smart Optimization Intelligence

- Added a local, explainable recommendation engine using Android-reported battery, charging, available-memory, low-memory and thermal signals.
- Added explicit user approval to save a recommended Nexos profile.
- Added refreshable device-signal status and a decision history that labels profile choices as preferences, not system changes.
- Corrected launch history semantics: reading a saved profile is not reported as an applied system optimization.
- No Shizuku privileged operation, CPU/GPU tuning, thermal-limit change, process killing, or FPS boost is implemented.

**Version:** `2.0.0-beta.6` (version code `16`). Android compilation and real-device verification are pending.

## 2.0.0-beta.7 — Advanced Device Intelligence & Guided Gaming Controls

- Added a local, read-only diagnostics engine for battery, memory pressure, Android thermal status, measured app-accessible storage and display refresh-rate information.
- Added explicit diagnostic severity/status labels and a manual recheck action.
- Added guided shortcuts to Android Display, Battery Saver and Storage settings. These open system settings only; Nexos does not silently change device settings.
- Diagnostics do not claim FPS/GPU/CPU improvements and do not execute Shizuku commands.
- Version: `2.0.0-beta.7` (version code `17`).


## 2.0.0-beta.8 — Game-aware Launch Automation

- Added an explicit per-game opt-in for launch-time profile automation in Game Details.
- At launch, Nexos evaluates Android-reported thermal, low-memory and battery signals and may update only that game's saved Nexos profile.
- Severe thermal pressure selects the conservative Standard preference; low-memory pressure or battery at/below 20% while not charging selects Balanced. Otherwise the existing profile is retained.
- Missing signals do not trigger guessed changes. Users can disable the rule per game at any time.
- Launch decisions are recorded as preference decisions, not applied Android optimizations. No Shizuku commands, system settings, process killing, thermal overrides, CPU/GPU tuning or FPS claims are introduced.

**Version:** `2.0.0-beta.8` (version code `18`). Compilation and real-device verification are pending.


## 2.0.0-beta.9 — Gaming Experience Intelligence
- Launch from Game Details now starts a tracked session when Android confirms the package has a launch activity.
- Prevented duplicate active sessions for the same game; switching tracked games closes the previous tracked session.
- Insights now include active playtime in per-game rankings and show tracked session count and average duration.
- Active session card shows the game's saved Nexos profile.
- Floating HUD identifies the active tracked game and uses its per-game profile when available.
- Tracking remains local and Nexos-initiated; external launcher activity is not monitored.
- Version: `2.0.0-beta.9` (version code `19`). Build and device verification pending.

## 2.0.0-beta.10 — Advanced Gaming Control & Device Intelligence
- Added centralized read-only Android device snapshot for RAM totals/availability/pressure threshold, battery percentage/charging/temperature, thermal status, app-accessible storage, display resolution/refresh rate and device/build identity.
- Added additional real telemetry to the Performance overview while preserving unavailable states for unsupported values.
- Added safe validation for persisted built-in profile values and fallback for corrupted/unknown profile names.
- Added recommendation dismissal; acceptance remains explicit and records a local decision-history entry.
- Added session-history recovery for malformed records, reversed timestamps and multiple interrupted active sessions.
- Hardened overlay startup by entering foreground before attaching the floating window and aborting cleanly if foreground startup fails.
- Persisted overlay enabled state and clear it when the service is destroyed.
- Added unit tests for recommendation rules, profile validation and session recovery.
- Updated CI to use the checked-in Gradle wrapper.
- Version: `2.0.0-beta.10` (version code `20`).

## 2.0.0-beta.11 — Gaming Intelligence & Experience Upgrade

- Added a pure local analytics layer for session duration, time-range overlap, per-game totals, average duration and saved-profile usage.
- Analytics now includes the active session in today/7-day totals, separates completed totals from active time, compares per-game time, shows a seven-day daily trend and recent tracked activity.
- Added backward-compatible optional session fields for the saved profile and Android-reported battery/thermal markers at session start and end. Existing beta.10 session JSON remains readable; older sessions show unavailable markers rather than fabricated values.
- Added battery percentage change and thermal-state transition summaries when both boundary readings exist. These are start/end markers, not continuous monitoring.
- Added recommendation confidence, evidence keys and expected-benefit explanations. Dismissed recommendations persist and remain hidden until the underlying evidence changes.
- Updated app version to `2.0.0-beta.11` (version code `21`).
- Preserved application ID, namespace, minSdk, SDK/Gradle/dependency versions, existing preference keys, navigation and update/overlay integrations.
- Added unit tests for analytics range calculations, profile usage and recommendation evidence/dismissal identity.


## 2.0.0-beta.12 — Final planned beta stabilization

- Updated application version to `2.0.0-beta.12` (version code `22`).
- Replaced the update manager's numeric-only comparison with SemVer-style core and prerelease ordering, including stable-after-prerelease behavior.
- Added regression tests for beta.11 → beta.12 ordering, beta → stable ordering, numeric prerelease identifiers, release-candidate ordering and equality.
- Corrected Shizuku package detection to the official package ID `moe.shizuku.privileged.api`.
- Hardened read-only thermal, storage and display information reads so unavailable Android services or OEM exceptions return unavailable states instead of being treated as healthy/fabricated values.
- Added the normal `INTERNET` permission required by the optional HTTPS update manager and removed unused `POST_NOTIFICATIONS` permission; foreground-service notification behavior remains Android-controlled.
- Removed false-positive Shizuku service/consent/connection reporting. The UI now clearly states that binder/API integration is not implemented and privileged operations are disabled.
- Preserved the existing application ID, minSdk, compile/target SDK, Gradle/AGP/Kotlin/dependency versions, SharedPreferences keys and session JSON format.
- Build, JUnit, lint, APK and physical-device verification remain pending; the Gradle wrapper could not download Gradle 8.9 in the isolated environment.
