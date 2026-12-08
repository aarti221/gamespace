# Test report — NEXOS 2.0.0-beta.13

## Source inspection

- [x] Opened the supplied beta.12 ZIP directly.
- [x] Verified ZIP CRC integrity.
- [x] Inspected Gradle configuration, manifest, MainActivity, OverlayService, existing diagnostics/analytics/session/update/Shizuku source, tests and release documentation.
- [x] Preserved application ID `com.nexos.app`, minSdk 26, compileSdk 35, targetSdk 35 and JVM target 17.
- [x] Preserved the existing NEXOS feature classes and preference/session formats.
- [x] Updated version to `2.0.0-beta.13` / version code `23`.

## Beta.13 implementation checks

- [x] Centralized `FloatingWindowManager`.
- [x] AURA launcher and top HUD.
- [x] Seven mini-app types.
- [x] Window dragging, resizing, minimizing/restoring, closing, focus/front ordering and display-boundary clamping.
- [x] Window position/size persistence.
- [x] Quick Notes local persistence.
- [x] Safe calculator parser.
- [x] Shared performance provider with unavailable states.
- [x] Device information from Android APIs.
- [x] Timer persistence.
- [x] Optional active-media-session integration.
- [x] MediaProjection screenshot/recording consent flow.
- [x] CameraManager flashlight.
- [x] Brightness slider with WRITE_SETTINGS gating.
- [x] AURA settings and documentation.
- [x] Beta.13 pure Kotlin unit-test source added.

## Executed checks

| Check | Result |
|---|---|
| ZIP integrity | PASS |
| AndroidManifest XML parse | PASS |
| FileProvider XML parse | PASS |
| Pure Kotlin calculator/window/timer smoke test | PASS |
| Gradle startup | BLOCKED |
| `testDebugUnitTest` | NOT RUN |
| `lintDebug` | NOT RUN |
| `assembleDebug` | NOT RUN |
| Physical-device QA | NOT RUN |

### Gradle blocker

The checked-in Gradle wrapper is configured for Gradle 8.9. The execution environment has no reachable `services.gradle.org`, so the wrapper cannot download the distribution and Gradle cannot start. This is the same type of infrastructure limitation recorded for beta.12. Therefore no APK is claimed as successfully built.

## Required real-device validation

- Android 13/14/15/16 where available.
- Overlay permission grant/revoke.
- Landscape and portrait rotation.
- Multiple simultaneous windows.
- Window drag/resize/minimize/restore/focus.
- Game touch behavior around overlay bounds.
- Service restart and OEM process management.
- Media notification-listener access and playback controls.
- MediaProjection screenshot and recording.
- Flashlight capability/error handling.
- Brightness special access.
- Timer continuity while minimized.
- Notes persistence after service/process restart.
