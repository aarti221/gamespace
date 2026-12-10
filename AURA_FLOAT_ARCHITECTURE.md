# NEXOS AURA FLOAT — beta.13 architecture

## Product direction

NEXOS is a real Android game manager with a lightweight floating multitasking layer. The implementation intentionally avoids placebo "boost" controls when Android does not provide a public, third-party API for the requested action.

## Existing modules preserved

- Game library and package discovery
- Game profiles and local preferences
- Gaming session history and analytics
- Device diagnostics/intelligence
- Update verification infrastructure
- Existing Shizuku disclosure class
- Existing navigation and storage formats

## AURA FLOAT runtime

`OverlayService` owns one `WindowManager` instance and a small registry of floating windows. `TYPE_APPLICATION_OVERLAY` is used after explicit overlay permission is granted.

Windows currently implemented:

1. Performance — real Android telemetry only; exact game FPS is unavailable unless a supported source is added.
2. Calculator — local safe parser with operator precedence.
3. Quick Notes — local autosave to app preferences.
4. Timer — monotonic elapsed-time calculation with pause/reset.
5. Device Info — Android-reported device and battery information.
6. Quick Tools — flashlight and Android display-settings shortcut.

A compact top HUD and left launcher are separate overlay windows. Floating panels use their own touch regions, so the rest of the game remains untouched.

## Performance data

`AuraPerformanceProvider` shares one telemetry source between the HUD and Performance window. It reports RAM, battery, battery temperature, refresh rate, process PSS and a best-effort system CPU sample. FPS is deliberately null rather than fabricated.

## Why unsupported boost controls are absent

Android does not expose a universal public API allowing a normal third-party app to force another game's CPU/GPU clocks, OEM game mode, exact FPS, GPU utilization, or background-process killing on modern Android. In particular, Android 14+ restricts `ActivityManager.killBackgroundProcesses()` for third-party apps to their own processes. Device/OEM game-mode interventions are controlled by the platform/OEM and are not a universal third-party control surface.

## Persistence

Window positions and sizes are stored locally per window type. Restored positions are clamped to the current display bounds.
