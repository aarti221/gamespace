# Changelog

## 2.0.0-beta.3 — Advanced Game Control Center

Version name `2.0.0-beta.3`, version code `13`. Built on the uploaded source, which was **1.0.0 (code 10)**, not beta.2.

### Added
- **Game Control Center** (opens when a game is selected in the Library): icon, name, package, installed-app info, Launch, per-game profile, session tracking, display info, gaming tools, permission/capability status, Shizuku status. Landscape/wide two-column layout, reduced-motion support.
- **Per-game profiles** Balanced / Performance / Battery Saver / Custom, stored per package (`nexos_game_settings_v1`), restored on reopen. 1.0.0 values are migrated. Profiles are SAVED PREFERENCES plus guidance; the UI states that nothing is applied to Android.
- **Session tracking:** one active session at a time, persisted across restarts, auto-start on launch through NEXOS (per-game toggle), history, per-game and total time.
- **Gaming tools:** open game, start/stop session, performance monitor, device temperature, RAM info, profile settings (scroll), Android settings shortcuts, Shizuku status.
- **Display:** refresh-rate info and supported modes, brightness and timeout readouts, shortcuts to Android Display settings. Nothing is changed silently.
- Unit tests for profile storage and session tracking.

### Fixed
- Session total ignored ended time while a session was active.
- Starting a session while another was active created duplicate open sessions (older duplicates are repaired on load).
- Shizuku detection used a wrong package id (`com.shizuku`); now `moe.shizuku.privileged.api`, with real binder/permission checks via the official API.
- Launching an uninstalled or invalid package failed silently; now reported.
- Dashboard selection no longer hijacks the Library or the Back button.
- Bottom navigation shows labels only for the selected item (7 tabs on small screens).
- CI uses the pinned Gradle wrapper, runs unit tests, uploads test reports.

### Limited / not implemented
- Games launched outside NEXOS are not detected (would need Usage Access).
- No privileged operations: Shizuku-dependent tuning is reported UNSUPPORTED.
- No FPS/GPU telemetry.

## 1.0.0 — Final Integration and Release

Date: 2026-12-06

### Quality assurance
- Full project inspection; previous milestones not assumed complete.
- **Bug fixed:** session history was persisted but not restored; `sessions` started empty and `LaunchedEffect` re-persisted empty, wiping `nexos_sessions`. `loadSessions` now used; `sessions` restored from local persistence; `activeSession` restored. 
- **Bug fixed:** stale UI strings (version, "Not integrated yet" for signed update manager / session history, already-implemented features) corrected for honesty.
- **Bug fixed:** stale-string/version corrections; version bumped to 1.0.0.
- Structural checks: brace/paren/bracket balance; no invalid `Modifier` syntax; no stale refs.
- **CI:** clean Gradle build; assembleDebug; assembleRelease; `gradle test`; artifact publishing; `gradle clean`.

### Testing state
- Build-green in CI; no unit-test or UI-test sources are present; on-device runtime/instrumented testing not performed in this environment. **Not production-ready.**

## 0.9.0 — Secure Update System

Date: 2026-12-06

### Added

- Secure update system on a new `UpdateManager` layer and `UpdateCenter` UI.
- Current version display (name + code).
- Update availability check; release information; version comparison; update server status.
- Update download with progress and error handling.
- Installation handoff using Android-supported `PackageInstaller`-style system installer via `FileProvider` + `ACTION_VIEW`; system confirms; `REQUEST_INSTALL_PACKAGES` + `canRequestPackageInstalls`; routes to Android install-permission settings; install permissions explained.
- Update history (local persistent).

### Security
- Verify update authenticity; verify cryptographic signatures (`PackageManager.getPackageArchiveInfo` + `GET_SIGNING_CERTIFICATES` matching installed signer); SHA-256 checksum verification; never install unverified APK; never bypass Android installation protections; no signing secrets in repository; no private signing keys in APK; secure HTTPS only; honest "no update server configured" state.

### Release management
- GitHub Actions prepared for debug builds, release builds, artifact publishing, versioned release packages; optional signing via GitHub secrets (`ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`); no secrets committed.

## 0.8.0 — Floating Gaming Overlay

Date: 2026-12-06

### Added

- Optional floating gaming control overlay via a real Android `OverlayService`.
- Floating Nexos icon; expandable compact panel.
- Session timer; battery status; thermal status; selected gaming profile; monitoring controls; return-to-Nexos; close overlay action.
- Overlay permission handling: explains permission; routes to Android settings (`Settings.ACTION_MANAGE_OVERLAY_PERMISSION`); detects `Settings.canDrawOverlays`; handles permission revocation; disable option.
- Foreground-service compliance: `SYSTEM_ALERT_WINDOW`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `POST_NOTIFICATIONS`, Android-14 `foregroundServiceType`, notification channel; `startForeground`.
- Lightweight design; battery-conscious 2s refresh; no background processing when disabled; `FLAG_NOT_FOCUSABLE` so touch input is not intercepted; no unnecessary services.

### Scenarios
- Permission denial, permission revocation, app closure, overlay reopening and device rotation are handled (re-check permission; stopSelf when revoked; remove view on destroy; re-add on restart; compact responsive layout). Compile verified in CI; on-device verification recommended.

## 0.7.0 — Landscape Gaming Dashboard

Date: 2026-12-06

### Added

- Premium landscape-oriented gaming control center on a new Dashboard tab:
  - LEFT PANEL: Nexos branding, game library, favorites, navigation.
  - CENTER PANEL: selected game, artwork/application icon, launch button, selected optimization profile, session controls.
  - RIGHT PANEL: device information, thermal status, memory, battery, monitoring availability.
  - BOTTOM AREA: session duration, quick tools, performance status.
- Responsive layout; landscape orientation support; portrait mode preserved.
- Real game launching; working navigation; working profile selection; real device metrics; correct empty states; no decorative controls.

### Design
- Deep navy background, electric-blue highlights, cyan accents, premium dark cards, clean typography, efficient transitions.

## 0.6.0 — Smart Optimization Engine

Date: 2026-12-06

### Added

- Genuine, device-aware optimization system on the Optimizer tab:
  - Profiles: Standard, Balanced, Performance, Extreme.
  - Each profile exposes description, intended use, supported actions, compatibility requirements, expected trade-offs and current status.
  - Capability classification per profile (AVAILABLE / LIMITED / UNSUPPORTED / PERMISSION REQUIRED).
- Per-game profiles: assign a profile to each game; read back on launch; launch detects selected game, reads saved profile, and records what was actually applied.
- Action history recording what was actually applied, with reset/reversal.
- Reset to Standard and reset action history.

### Safety

- Only reviewed, supported and reversible actions are applied; nothing hidden or irreversible.
- No silent app killing, no disabling security protections, no system-setting changes without clear user consent.
- No FPS improvement claimed unless reliably measured.
- Extreme is safety-gated and unavailable in this build.
- Compatibility checks and error handling; user confirmation when necessary.

## 0.5.0 — Live Performance Monitoring

Date: 2026-12-06

### Added

- Live performance monitoring dashboard on the Performance tab:
  - Start/stop monitoring control and manual refresh.
  - Live metric cards for memory usage, app process memory, CPU information, CPU utilization, display refresh rate, thermal status, battery status, storage information, GPU information and FPS.
- Capability classification for every metric as AVAILABLE, LIMITED, UNSUPPORTED or PERMISSION REQUIRED, with the reason shown when unavailable.
- Historical samples retained while monitoring for reliable metrics.

### Engineering

- Monitoring uses a battery-conscious 2 second update interval while active.
- No continuous background service; monitoring is lifecycle-aware via composable effect.

### Limitations

- CPU utilization, GPU information and FPS reporting remain unavailable or permission-gated in this build.

## 0.4.0 — Shizuku Integration

Date: 2026-12-06

### Added

- Dedicated Shizuku integration layer (`ShizukuManager`) keeping privileged capability detection separate from the UI.
- Shizuku installation detection via package visibility.
- Shizuku service running detection.
- Connection status with verified-only semantics.
- Supported capabilities list and connection diagnostics.
- User-controlled consent flow persisted locally.
- Shizuku status and permissions screen: service status, permission status, diagnostics, capabilities, explanations, enable/disable actions and graceful unavailable states.
- App continues to work normally without Shizuku.

### Changed

- Home capability status and Settings integrations entry now reflect live Shizuku detection state.

### Limitations

- Shizuku privileged operations and UserService execution are not executed in this build; status and consent gating are surfaced only.

## 0.3.0 — Device Intelligence + Gaming Sessions

Date: 2026-12-06

### Added

- Device Intelligence dashboard on the Performance tab:
  - Device overview: Android version / API level, manufacturer and model, memory, battery level, battery temperature (when exposed by Android).
  - Memory information card.
  - Battery status card (level, charging state, temperature when exposed).
  - Thermal intelligence card (current status, capability availability, user guidance) using the Android-supported `PowerManager.getCurrentThermalStatus()` API.
  - Display information card (resolution, refresh-rate capability).
  - Storage information card (available / total storage).
  - Metric availability card honestly marking CPU/GPU/FPS sampling as not yet integrated.
- Gaming session system:
  - Start session, end session, elapsed time tracking, selected game tracking.
  - Session history persisted locally and recent sessions / total recorded gaming time display.
- Home screen now hosts the gaming sessions section with active session control and recent sessions.

### Fixed

- NEXOS 0.2.0 build failure: replaced invalid `FilterChip` usage with a custom `FilterPill` composable.
- NEXOS 0.2.0 build failure: replaced invalid `Text` alignment parameter with `TextAlign.Center`.
- NEXOS 0.3.0 build failure: replaced non-existent `android.os.ThermalManager` / `Context.THERMAL_SERVICE` references with the real Android `PowerManager` thermal API.
- NEXOS 0.3.0 build failure: replaced removed `Context.getExternalStorageDirectory()` with supported storage APIs.

### Limitations

- Thermal status is read via Android-supported polling; no synthetic values are ever reported.
- CPU utilization, GPU utilization / frequency, game FPS and frame pacing remain not sampled in this build.
- Shizuku, floating overlay, signed update manager and full historical session graphs remain not integrated.

## 0.2.0 — Smart Game Library

Date: 2026-12-06

### Added

- Complete Game Library on the Library tab:
  - Launchable app discovery via Android package metadata, respecting Android 11+ package visibility, scanning off the main thread.
  - Library persistence locally (SharedPreferences) for favorites, game classification, removal and added timestamps.
  - Filters: All apps / My games / Favorites.
  - Search across library entries.
  - Sorting by name and by recently added.
  - Game details screen (status, added date, classification, favorite state, launch, remove).
- Remove from library action that does not uninstall the application.

### Changed

- Library screens now scroll vertically via a scrollable column.
- Optimizer "Extreme" profile is now safety-gated and not selectable.
- Settings switches (haptic feedback, reduced motion) now persist.

### Fixed

- Library error state is cleared on a successful refresh.
- Entries for apps that are no longer installed are pruned as stale.

### Limitations

- GPU utilization, exact FPS, frame pacing, CPU sampling and thermal-aware execution remain unavailable or unverified in this build.
- Shizuku, floating overlay, signed update manager and session history remain not integrated.
- App icons are rendered via initial tiles pending a dedicated icon-loading component.

## 0.1.0 — Foundation

- Initial clean foundation: Compose navigation shell, Home snapshot, Library discovery/search/launch, Monitor availability states, Optimizer profile storage, Settings shell.

## 2026-12-06 — Repo transfer

- Project source transferred into the `gamespace` GitHub repository.
- `Nexos-Foundation-0.2.0.zip` delivered as the complete updated project archive.
