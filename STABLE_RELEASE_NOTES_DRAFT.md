# NEXOS 2.0.0 Stable — Release Notes Draft

> **DRAFT ONLY — NOT A RELEASE ANNOUNCEMENT.** Do not publish until the stable release checklist is complete and a signed release build has passed verification.

## NEXOS 2.0.0

NEXOS is an Android gaming command center for organizing launchable games, tracking NEXOS-started gaming sessions, reviewing device-reported information and managing local gaming preferences.

### Planned stable scope

- Game library with installed launcher-app discovery, search, favorites and game classification.
- Per-game saved profile preferences and opt-in launch-time profile recommendations.
- NEXOS-initiated gaming session tracking and locally calculated session analytics.
- Device diagnostics using supported Android APIs for memory, battery, thermal status, storage and display information.
- Explainable optimization recommendations that do not silently modify Android system settings.
- Optional floating HUD, subject to Android overlay and foreground-service restrictions.
- Local session history and user preferences preserved across compatible in-place upgrades.
- Honest unavailable states for unsupported FPS, GPU and CPU metrics.

### Important limitations

- Session tracking does not observe every game launched outside NEXOS.
- Exact FPS, GPU utilization/frequency and CPU utilization/frequency are not provided unless a reliable supported implementation is added and verified.
- Thermal and battery analytics use Android-reported values and may be unavailable or coarse on some devices.
- Shizuku binder/API integration is not included in beta.12; no privileged Shizuku operation is available.
- In-app update delivery is unavailable until an update server is configured.
- Overlay availability depends on user permission, Android version and device/OEM background restrictions.

### Before publication

Replace this draft with the verified stable version number/build, supported Android range, final tested device matrix, signed APK checksum, actual test results and resolved known-issue list.
