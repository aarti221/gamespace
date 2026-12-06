# NEXOS — Enter the Game. Control the Experience.

**Smart Game Library Release · version 0.2.0 · Android / Kotlin / Jetpack Compose**

Nexos is being built as a device-aware gaming hub. This source archive extends the 0.1.0 foundation with a complete, functional Game Library, not a claim that every feature in the master specification is already complete.

## Included and functional in this release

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
- GitHub Actions debug/release build workflow.

## Game Library features in 0.2.0

- Launchable app discovery via Android package metadata (package visibility respected, scanning off main thread).
- Game Library persisted locally (favorites, game classification, removal, timestamps).
- Library filters: All apps / My games / Favorites.
- Library search.
- Sorting by name and by recently added.
- Game details screen with status, classification, favorite state and launch.
- Remove from library without uninstalling the application.

## Not implemented yet (explicitly)

- Shizuku API / UserService and privileged operations.
- Real CPU/GPU/FPS samplers and historical graphs.
- Per-game performance profiles and per-game tuning.
- Floating overlay and landscape cockpit.
- Thermal-aware optimizer execution and rollback.
- Signed intelligence-data updates, APK update downloader and session history.
- Full persistent settings for every switch (haptics and reduced motion now persist; remaining switches are local-state only).

The profile selector currently stores a user preference only. It does **not** change CPU/GPU clocks, kill background processes, bypass Android restrictions, or claim a performance gain.

## Build

Open the project in Android Studio with JDK 17, or run:

```bash
./gradlew assembleDebug
```

The APK is produced at `app/build/outputs/apk/debug/app-debug.apk`.

## GitHub Actions

Push this project to a GitHub repository. The workflow at `.github/workflows/android.yml` builds debug and release APKs and uploads them as workflow artifacts.

## Compatibility and privacy

- minSdk 26, compile/target SDK 35.
- The app uses package visibility to discover launcher activities. Android/OEM restrictions may affect results.
- Device snapshots are read locally. This foundation does not upload device data.
- Exact FPS and GPU utilization are not universally exposed by public Android APIs; Nexos reports them as unavailable until a reliable supported measurement path exists.

## Development sequence

1. Foundation, visual system and navigation (0.1.0).
2. Library persistence, search, favorites and game classification (0.2.0).
3. Device capability registry and efficient metric samplers.
4. Shizuku connection and reviewed, reversible operation registry.
5. Performance graphs and session history.
6. Landscape dashboard.
7. Floating overlay.
8. Settings and secure update channels.
9. Device testing, profiling and release verification.
