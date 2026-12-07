# Test report — NEXOS 2.0.0-beta.7

## Source checks
- [x] Source ZIP integrity checked before editing.
- [x] Version metadata updated to `2.0.0-beta.7` / version code `17`.
- [x] Added pure local diagnostics rules for battery, memory pressure, thermal status, storage and display refresh rate.
- [x] Added explicit diagnostic status/severity labels and manual recheck.
- [x] Added explicit Android Settings shortcuts for Display, Battery Saver and Storage.
- [x] Settings shortcuts only launch system settings; no silent system changes or Shizuku commands are executed.
- [x] Documentation updated.

## Not verified
- [ ] Gradle compilation / APK packaging.
- [ ] Physical-device runtime and OEM-specific settings intent availability.
- [ ] UI interaction, rotation and accessibility testing.

## Limitations
- Storage measurement uses the app-accessible external files area and is not a full device-wide storage audit.
- Thermal status is unavailable on Android versions below the supported API or devices that do not expose it.
- Refresh rate is the currently reported display mode, not a promise that a game is rendering at that rate.
- CPU/GPU utilization and game FPS remain unavailable; no synthetic values are displayed.
- Guided settings actions require the user to make any changes within Android Settings.


## 2.0.0-beta.8 source checks
- [x] Added deterministic local game launch profile decision engine.
- [x] Added per-game opt-in persisted in SharedPreferences.
- [x] Launch-time rules update only the selected game's saved Nexos profile.
- [x] Missing device signals preserve the existing profile.
- [x] Launch decision history explicitly records preference-only behavior.
- [x] Updated version to `2.0.0-beta.8` / version code `18`.
- [ ] Gradle compilation / APK packaging.
- [ ] Physical-device UI and launch-flow verification.

## Limitations
- Automation runs only when the user launches a game from its NEXOS Game Details screen. It does not monitor or intercept launches made by other launchers.
- Profile selection changes a Nexos preference only; it does not alter Android performance settings.
- Thermal and battery signals depend on Android device/API availability.
