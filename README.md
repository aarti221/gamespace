# NEXOS 2.0.0-beta.13 — AURA FLOAT

Beta.13 is an incremental upgrade of the beta.12 project. The existing NEXOS application ID (`com.nexos.app`), game library, session tracking, analytics, diagnostics, optimizer, Shizuku status screen and update workflow are preserved.

## AURA FLOAT

AURA FLOAT adds a real Android `WindowManager` overlay environment for landscape gaming:

- Slim left-edge launcher with collapse/expand and hide-all controls.
- Top performance HUD using shared Android telemetry.
- Independently movable, resizable, minimizable and closable mini-windows.
- Performance, Calculator, Quick Notes, Music Player, Timer, Device Info and Quick Tools.
- Local notes persistence and safe calculator expression parsing.
- Timer state persistence.
- Android MediaSession controls when notification-listener access is granted.
- MediaProjection consent flow for screenshots and screen recording.
- CameraManager flashlight control.
- Optional system brightness control when Android WRITE_SETTINGS access is granted.
- Local AURA settings for auto-open, opacity, reduced glow/motion and refresh interval.

### Important Android limitations

Exact game FPS and universal GPU/CPU utilization are not exposed through a reliable public API to an ordinary Android application. AURA FLOAT therefore shows `Unavailable` rather than inventing values.

Overlay windows can intercept touches inside their own bounds. AURA FLOAT uses compact, movable and minimizable windows, but Android does not provide a universal way for an overlay to be simultaneously touchable and perfectly transparent to the game beneath it.

Screen capture and recording require explicit MediaProjection user consent. Brightness control requires the appropriate Android system-write access. Music controls require notification-listener access for active-session discovery.

## Build

The project keeps the beta.12 Gradle/AGP/Kotlin toolchain and updates only the application version to:

- `versionName = 2.0.0-beta.13`
- `versionCode = 23`

Run in a network-enabled Android/Gradle environment:

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug
```

Physical-device QA is required for overlay lifecycle, MediaProjection, media-session access, flashlight, rotation and OEM background-process behavior.

# NEXOS — Control the Game. Command the Device.

**AURA FLOAT Gaming Environment + Smart Game Library + Device Intelligence + Shizuku Status + Analytics + Secure Updates · version 2.0.0-beta.13 · Android / Kotlin / Jetpack Compose**

Nexos is being built as a device-aware gaming hub. This source archive extends the 0.1.0 foundation with the complete, functional Game Library (0.2.0), the Device Intelligence and gaming session tracking system (0.3.0), and the Shizuku status-disclosure layer (0.4.0; privileged API integration remains unimplemented). It is not a claim that every feature in the master specification is already complete.

## Current beta status — 2.0.0-beta.13

This is the thirteenth Nexos 2.0 beta source update. It introduces the refreshed indigo/cyan/violet identity and launch reveal while retaining the 1.0.0 feature modules. The in-app beta release feed is **not configured** in this build; no live beta update is available yet. The beta.13 source archive builds on the inspected beta.12 project and retains its application identity and persisted data formats. A local Gradle build must be run in an environment with the configured Gradle distribution and Android SDK; no GitHub Actions run is claimed by this archive.

## Included from the 1.0.0 foundation

- Native Kotlin + Jetpack Compose application.
- Original dark navy / electric-blue visual direction.
- Scrollable Home, Library, Performance, Optimizer and Settings screens.
- Bottom navigation and animated screen changes.
- Installed launchable-app discovery using Android package metadata.
- Search across discovered launchable apps.
- Launch installed applications from the Library.
- Persistent selected performance profile.
- Live system-reported memory, battery level, battery temperature (when exposed), and display refresh rate.
- Honest unavailable states for GPU utilization and exact FPS.
- Device Intelligence dashboard: device overview, memory, battery, thermal, display and storage information.
- Android-supported thermal status via `PowerManager.getCurrentThermalStatus()` with guidance states.
- Gaming session tracking: start, end, elapsed time, selected game, persistent session history and recent/total recorded gaming time.
- GitHub Actions debug/release build workflow.
- Live performance monitoring dashboard with capability classification and start/stop control (0.5.0).

## Device Intelligence features in 0.3.0

- Device overview: Android version / API level, manufacturer and model, memory, battery level, battery temperature (when exposed).
- Memory information card.
- Battery status card (level, charging state, temperature when exposed).
- Thermal intelligence card (current status, capability availability, user guidance) using Android-supported APIs.
- Display information card (resolution, refresh-rate capability).
- Storage information card (available / total storage).
- Metric availability card honestly marking CPU/GPU/FPS sampling as not yet integrated.
- Gaming sessions persisted locally; recent sessions and total recorded gaming time.

## Shizuku capability status

- NEXOS can detect whether the Shizuku manager app is installed (`moe.shizuku.privileged.api`).
- The current beta does **not** include Shizuku's binder/API dependency or a real permission handshake.
- Package presence is not treated as proof that the service is running or that NEXOS is authorized.
- The UI explicitly reports that the connection is not integrated; no privileged operation or Shizuku command is available.
- No fake consent toggle or fabricated capability list is shown.

## Live performance monitoring features in 0.5.0

- Live monitoring dashboard with start/stop control and manual refresh.
- Live metric cards for memory usage, app process memory, CPU information, CPU utilization, display refresh rate, thermal status, battery status, storage information, GPU information and FPS.
- Every metric is classified as AVAILABLE, LIMITED, UNSUPPORTED or PERMISSION REQUIRED, with the reason shown when unavailable.
- Historical samples retained while monitoring for reliable metrics.
- Battery-conscious update interval (2 seconds) while monitoring; no continuous background service.
- Lifecycle-aware monitoring via composable effect; clear unavailable states.

## Secure update system features in 0.9.0

- `UpdateManager` + `UpdateCenter` update center.
- Current version display; update availability check; release information; version comparison; download progress; download error handling; installation handoff via Android-supported system installer; update history.
- Security: verify update authenticity; verify cryptographic signatures; SHA-256 checksum; never install unverified APK; never bypass Android installation protections; no signing secrets in repository; no private signing keys in APK; secure HTTPS; install permissions explained.
- Honest "no update server configured" state.
- GitHub Actions prepared for debug/release builds, artifact publishing, versioned release packages; optional signing via GitHub secrets; no secrets committed.

## Floating gaming overlay features in 0.8.0

- Optional floating Nexos control overlay via a real Android `OverlayService`.
- Floating Nexos icon; expandable compact panel; session timer; battery status; thermal status; selected profile; monitoring controls; return-to-Nexos; close overlay.
- Overlay permission explained; grant via Android settings; `Settings.canDrawOverlays`; permission revocation handled; disable option.
- Foreground-service compliance; lightweight; battery-conscious; no background processing when disabled; does not block touch input; responsive; landscape/portrait; scenario handling (denial, revocation, app closure, reopening, rotation).

## Landscape gaming dashboard features in 0.7.0

- Premium landscape-oriented gaming control center on a new Dashboard tab.
- LEFT PANEL: Nexos branding, game library, favorites, navigation.
- CENTER PANEL: selected game, artwork/application icon, launch button, selected optimization profile, session controls.
- RIGHT PANEL: device information, thermal status, memory, battery, monitoring availability.
- BOTTOM AREA: session duration, quick tools, performance status.
- Responsive landscape layout; landscape orientation support; portrait mode not broken.
- Working navigation, real game launching, working profile selection, real device metrics, correct empty states; no decorative controls.
- Design: deep navy background, electric-blue highlights, cyan accents, premium dark cards, clean typography, efficient transitions.

## Smart optimization engine features in 0.6.0

- Profiles: Standard, Balanced, Performance, Extreme.
- Each profile exposes description, intended use, supported actions, compatibility requirements, expected trade-offs and current status.
- Capability classification per profile (AVAILABLE / LIMITED / UNSUPPORTED / PERMISSION REQUIRED).
- Per-game profiles: assign a profile to each game; launch reads saved profile and records what was actually applied.
- Action history with reset/reversal; reset to Standard; reset action history.
- Safety: only reviewed, supported, reversible actions; no hidden or irreversible modifications; no silent app killing; no disabling security protections; no system changes without clear consent; no FPS claim without measurement; Extreme safety-gated.

## Game Library features in 0.2.0

- Launchable app discovery via Android package metadata (package visibility respected, scanning off main thread).
- Game Library persisted locally (favorites, game classification, removal, timestamps).
- Library filters: All apps / My games / Favorites.
- Library search.
- Sorting by name and by recently added.
- Game details screen with status, classification, favorite state and launch.
- Remove from library without uninstalling the application.

## Not implemented yet (explicitly)

- Shizuku privileged operations and UserService execution; the 0.4.0 integration layer detects status and gates consent, but does not execute privileged commands yet.
- Real CPU/GPU/FPS samplers and historical graphs.
- Per-game performance profiles and per-game tuning.
- Floating overlay and landscape cockpit.
- Signed intelligence-data updates, APK update downloader and full historical session graphs.
- Full persistent settings for every switch (haptics and reduced motion persist; remaining switches are local-state only).
- Real CPU/GPU/FPS samplers and historical graphs; live monitoring in this build reports unavailable states honestly.

The profile selector currently stores a user preference only. It does **not** change CPU/GPU clocks, kill background processes, bypass Android restrictions, or claim a performance gain.

## 2.0.0-beta.11 — Gaming Intelligence & Experience Upgrade

- Adds local analytics calculations for session duration, interval overlap, per-game totals, averages and profile usage.
- Today and rolling 7-day totals include tracked sessions that overlap the time window, including an active session.
- Adds a seven-day daily trend, recent activity, per-game comparison and session profile summaries.
- New sessions store their selected NEXOS profile and Android-reported battery/thermal markers at start and end. These JSON fields are additive; existing beta.10 records load with unavailable marker values.
- Shows battery percentage change and thermal-state transitions only when both boundary readings are available; these are not continuous telemetry.
- Smart recommendations show evidence confidence and expected benefit, and dismissal persists until the underlying evidence changes.
- Version: `2.0.0-beta.11` (version code `21`).

**Known beta.11 gaps:** session telemetry is sampled only at session boundaries; no continuous battery/thermal graphs are collected. Custom profile authoring remains unimplemented. Physical-device upgrade, overlay and lifecycle testing remain required. Exact FPS/GPU/CPU measurements remain unavailable.

## 2.0.0-beta.10 — Advanced Gaming Control & Device Intelligence

- Preserves the beta.9 application ID, namespace, SharedPreferences keys, existing JSON formats, package discovery, Compose navigation, Shizuku status layer, update center and existing feature screens.
- Adds a centralized, read-only `DeviceIntelligence` snapshot using Android APIs for available/total RAM, memory threshold/pressure, battery percentage and charging state, battery temperature when exposed, thermal status where supported, app-accessible storage, screen resolution, refresh rate, Android release/API level and device manufacturer/model.
- Adds measured device values to the Performance overview. Null/unexposed values remain explicitly unavailable; no FPS, GPU utilization or CPU-frequency estimates are fabricated.
- Validates saved profile names before use and falls back safely if stored profile data is invalid. Standard, Balanced and Performance remain selectable; Extreme remains safety-gated/unavailable.
- Adds recommendation dismissal while retaining explicit acceptance and local decision history. Recommendations change only saved Nexos profile preferences.
- Repairs interrupted session history on load by dropping malformed rows, clamping reversed timestamps and closing older duplicate active sessions while preserving the newest active session.
- Starts the overlay foreground notification before attaching the overlay view; a foreground-start failure now aborts service startup instead of continuing without foreground status. Overlay enabled state is persisted and cleared when the service stops.
- Adds JVM unit tests for recommendation rules, profile validation and session recovery.
- GitHub Actions now invokes the repository Gradle wrapper rather than relying on a globally installed Gradle command.

**Known beta.10 gaps:** custom user-defined profile authoring is not implemented; the profile set remains the existing built-in set. Overlay UI/service behavior, real-device telemetry, Android 14+ foreground-service behavior and upgrade-from-beta.9 data retention still require physical-device validation. The app still does not detect launches from other launchers or measure exact FPS/GPU/CPU utilization.

## Build and beta.10 upgrade

Open the project in Android Studio with JDK 17, or run:

```bash
./gradlew assembleDebug
```

The APK is produced at `app/build/outputs/apk/debug/app-debug.apk`. The debug variant has the existing `.debug` application ID suffix and installs alongside the release app rather than upgrading it.

To upgrade an installed beta.11 release, build/install the **release** variant signed with the same signing key used for beta.11. An unsigned release or a different signing key cannot update the installed app in place. Back up important data before physical-device testing. Beta.12 does not change the beta.11 session JSON format or preference keys, so existing beta.11 records remain readable. Back up important data before physical-device testing.

## GitHub Actions

Push this project to a GitHub repository. The workflow at `.github/workflows/android.yml` builds debug and release APKs and uploads them as workflow artifacts.

## Manifest permissions

- `INTERNET`: required by the optional HTTPS update-check/download code. No update server is configured in beta.13.
- `QUERY_ALL_PACKAGES`: used to discover installed launcher apps for the game library; justify this permission for the intended distribution channel.
- `SYSTEM_ALERT_WINDOW`: special app access requested only when the user enables the floating overlay.
- `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_SPECIAL_USE`: support the overlay's foreground service and Android 14+ special-use declaration.
- `REQUEST_INSTALL_PACKAGES`: supports the optional user-confirmed APK installer handoff; no update feed/server is configured.
- `POST_NOTIFICATIONS` is not declared in beta.13 because the app has no ordinary notification feature requiring it. The foreground service still supplies its required notification, with presentation controlled by Android.

## Compatibility and privacy

- minSdk 26, compile/target SDK 35.
- The app uses package visibility to discover launcher activities. Android/OEM restrictions may affect results.
- Device snapshots are read locally. This foundation does not upload device data.
- Exact FPS and GPU utilization are not universally exposed by public Android APIs; Nexos reports them as unavailable until a reliable supported measurement path exists.

## Development sequence

1. Foundation, visual system and navigation (0.1.0).
2. Library persistence, search, favorites and game classification (0.2.0).
3. Device capability registry and efficient metric samplers (in progress — device information and thermal status surfaced in 0.3.0; live monitoring in 0.5.0).
4. Shizuku connection and reviewed, reversible operation registry (planned; real binder/API integration is not yet implemented).
5. Performance graphs and full session history.
6. Landscape dashboard.
7. Floating overlay.
8. Settings and secure update channels.
9. Device testing, profiling and release verification.

## Known limitations

- **Not production-ready.** Beta.12 Android compilation, lint, JUnit execution and device runtime checks are pending; see `TEST_REPORT.md`. Features are reported complete only when implemented and verified.
- No update server is configured; no signing secrets are present; **release APK is unsigned** (optional secret-driven signing is prepared but not executed).
- Shizuku package presence can be detected; service state and permission are not verified because binder/API integration is absent. **No privileged operations are executed.**
- No real FPS/GPU/CPU-utilization sampling; no synthetic performance boosts; unavailable states are shown honestly.
- No silent system modification, no irreversible changes, no killing apps, no disabling security protections, no hidden data collection.
- Android-version-specific APIs are version-guarded (API 26 minSdk; API 28/30/34 features gated) but not emulated.
- Floating overlay requires user-granted `SYSTEM_ALERT_WINDOW` and a compliant foreground service. `REQUEST_INSTALL_PACKAGES` is only relevant to the optional APK update handoff, not to overlay operation; both flows require on-device verification.

## Test report

See `TEST_REPORT.md` for beta.13 checks. The Android Gradle build, JUnit task, lint and GitHub Actions run must be confirmed by an actual execution; this source package does not claim a successful APK build. **Not production-ready.**


## 2.0.0-beta.2 preview

This beta focuses on the redesigned gaming command center. Home now provides direct navigation to the Game Library and Performance Monitor, a clearer active-profile panel, reorganized device telemetry, and an explicit capability-status section. Metrics remain limited to values exposed by Android; exact FPS and GPU utilization are not fabricated.

**Version:** `2.0.0-beta.2` (version code `12`). The in-app beta update feed is not yet configured; this build does not claim live update delivery.


## 2.0.0-beta.4 — Gaming Overlay & Floating HUD

This milestone improves the existing optional overlay with draggable positioning, a compact-to-expanded HUD, one-second session/telemetry refresh while monitoring is active, and a shortcut that opens Android display settings. Overlay permission is still granted by the user in Android settings. Device/OEM restrictions may affect availability.

**Version:** `2.0.0-beta.4` (version code `14`). Build and on-device runtime verification are pending.


## 2.0.0-beta.5 — Advanced Gaming Intelligence

The Insights destination summarizes locally recorded completed gaming sessions: today's tracked time, rolling seven-day tracked time, recorded total, session count and top games by recorded duration. It also displays Android-reported battery percentage, available RAM and thermal status where supported, followed by informational recommendations.

These are not complete device-usage statistics. Only Nexos-tracked sessions are counted; exact FPS and GPU utilization are not fabricated. Recommendations do not alter system settings.

**Version:** `2.0.0-beta.5` (version code `15`). Compilation and device runtime verification are pending.


## 2.0.0-beta.6 — Smart Optimization Intelligence

The Optimizer now evaluates Android-reported battery percentage/charging state, available memory/low-memory status, and thermal status when supported. It produces an explainable recommendation and lets the user explicitly save the suggested Nexos profile. A local decision history records the choice. Profile selection remains a Nexos preference only: it does not alter CPU/GPU clocks, Android power mode, refresh rate, thermal protections, or background processes. No Shizuku privileged commands are executed.

**Version:** `2.0.0-beta.6` (version code `16`). Build and on-device verification are pending.

## 2.0.0-beta.7 — Advanced Device Intelligence & Guided Gaming Controls

The Performance screen now includes a local read-only diagnostics summary for Android-reported battery state, memory pressure, thermal status (where supported), app-accessible storage and current display refresh rate. Findings use explicit OK / NOTICE / WARNING / CRITICAL / UNKNOWN states. A manual recheck refreshes the snapshot. Guided controls open Android Display, Battery Saver and Storage settings; they do not modify settings automatically. Storage figures refer to the app-accessible storage area measured by the app and should not be interpreted as a complete device-storage audit. No Shizuku privileged operation, FPS/GPU sampler or synthetic performance metric is added in this beta.

**Version:** `2.0.0-beta.7` (version code `17`). Compilation and device runtime verification are pending.


## 2.0.0-beta.8 — Game-aware Launch Automation

- Per-game launch-time profile automation with explicit opt-in and an easy off switch.
- Uses Android-reported thermal, low-memory and battery conditions to select only a saved Nexos profile.
- Severe thermal pressure selects Standard; low-memory pressure or low battery selects Balanced; otherwise the current profile is retained.
- Unknown signals never cause a guessed change. Launch decisions are recorded as preference-only events.
- Automation runs only for launches initiated from the Nexos Game Details screen; it does not detect launches from other apps.
- No Android system settings, CPU/GPU clocks, thermal protections or background processes are changed.

**Current source version:** `2.0.0-beta.8` (version code `18`). Compilation and physical-device testing are pending.


## 2.0.0-beta.9 — Gaming Experience Intelligence

- Launching a game from its Game Details page now starts a Nexos-tracked session after confirming Android exposes a launch activity. If the app cannot be launched, no session is started.
- Starting a different tracked game closes the previous active Nexos session before opening the new one; starting the same active game's session does not create a duplicate.
- Insights now include the active session in the per-game time ranking and show tracked-session count and average duration per game.
- The active-session card shows that game's saved Nexos profile.
- Floating HUD now identifies the active tracked game and shows its per-game saved profile instead of always showing only the global profile.
- Session data remains local. Tracking is limited to launches initiated through Nexos Game Details and sessions explicitly started by the user; it does not monitor other launchers or infer actual foreground app usage.
- No Android system settings, CPU/GPU clocks, thermal protections, or background processes are modified.

**Version:** `2.0.0-beta.9` (version code `19`). Android compilation and physical-device verification are pending.


## 2.0.0-beta.12 — Final planned beta stabilization

- Version: `2.0.0-beta.12` (version code `22`).
- Corrected update version ordering for prerelease and stable versions; `2.0.0` now correctly sorts after `2.0.0-beta.12`.
- Corrected Shizuku status disclosure: the app package is detected using the official package ID, but service state and permission are not claimed without a real API/binder integration.
- Removed the local preference-based fake Shizuku consent state and disabled unsupported privileged capability claims.
- Preserved existing session JSON fields, SharedPreferences names, application ID, SDK and dependency configuration.
- Added version-comparison regression tests.
- Android Gradle build, JUnit, lint, APK installation and hosted CI remain unverified in this environment because Gradle 8.9 could not be downloaded. See `TEST_REPORT.md`.
- Beta.12 is **not** a stable release and is not release-ready until the outstanding verification and Shizuku/product decisions are resolved.
