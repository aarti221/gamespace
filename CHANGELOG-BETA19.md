# NEXOS 2.0.0-beta.19 — Real-Time Monitoring

## UI/UX
- Added a live telemetry card to the main NEXOS dashboard.
- Monitoring refreshes approximately once per second while the screen is visible.
- Keeps the game-first NEXOS experience while exposing real telemetry at a glance.

## Real telemetry
- CPU utilization: sampled from Linux `/proc/stat` deltas when available.
- RAM used/total/available: Android ActivityManager.
- Battery level/charging state/temperature: Android battery state.
- Thermal status: Android PowerManager thermal status where supported.
- Display refresh rate: Android display API.
- FPS: existing verified SurfaceFlinger/Shizuku provider only.
- Frame time: derived only from measured FPS.

## Integrity
- No random or simulated telemetry.
- No fake GPU utilization/frequency.
- Unsupported values show `Unavailable`.
- Existing AURA FLOAT/Game Manager architecture remains intact.

## Build note
The build environment available for this packaging run could not download Gradle 8.9 because external network access was unavailable, so an APK was not claimed as successfully built.
