# NEXOS AURA FLOAT — Architecture

## Existing architecture preserved
Beta.13 keeps the beta.12 application identity and existing feature classes. `MainActivity` remains the Compose application shell; `OverlayService` remains the existing foreground overlay service instead of adding a competing service.

## Overlay layers
1. `OverlayService` owns lifecycle, foreground-service startup/cleanup, permission-loss handling and MediaProjection capture/recording.
2. `FloatingWindowManager` owns the launcher, HUD and reusable floating-window lifecycle.
3. `AuraMiniAppType` and `FloatingWindowState` define the common mini-app/window model.
4. `AuraPerformanceDataProvider` is the shared telemetry source.
5. `AuraCalculatorEngine` is a pure safe expression parser.
6. `NexosMediaNotificationListener` provides the optional permission boundary used by Android `MediaSessionManager` for active-session discovery.
7. Existing NEXOS session/analytics/diagnostics classes remain outside the overlay layer.

## Window model
Each mini-window has a stable ID, type, position, size, visibility, minimized/maximized/focus state and z-order. The manager clamps positions to the current display and persists position/size in `nexos_prefs`.

## Touch model
Only the title bar starts dragging. Content remains interactive. A resize handle is provided at the bottom edge. Windows use `FLAG_NOT_TOUCH_MODAL` so touches outside the overlay window can continue toward the underlying application; touches inside a window are intentionally consumed.

## Performance model
A single `AuraPerformanceDataProvider` samples shared metrics instead of creating a polling loop per panel. Unsupported metrics are represented as unavailable with a reason. The HUD and performance panel consume the same provider.

## Media capture
Screenshot and recording use Android MediaProjection after explicit user consent. Recording uses a foreground-service mediaProjection type while active. Screenshot files are placed in the app's external Pictures directory and shared through the existing FileProvider.

## Persistence
Quick Notes, timer state, AURA preferences and window positions are stored locally in the existing `nexos_prefs` preference file. Existing session JSON and unrelated preferences are not renamed or reset.

## Extensibility
New mini-apps should be added to `AuraMiniAppType`, registered through `FloatingWindowManager.open`, and implemented in `buildContent`. The manager does not need a new overlay service for each mini-app.
