# NEXOS AURA FLOAT — Permission Matrix

| Capability | Android mechanism | When requested | Limitation |
|---|---|---|---|
| Floating windows | `SYSTEM_ALERT_WINDOW` / `Settings.canDrawOverlays` | User enables AURA FLOAT | Overlay permission does not grant arbitrary app content access |
| Foreground overlay service | `FOREGROUND_SERVICE` + special-use declaration | When overlay starts | Android/OEM lifecycle restrictions still apply |
| Screen capture | MediaProjection user consent | Screenshot/record action | Explicit consent required; secure windows remain protected |
| Screen recording | MediaProjection + `FOREGROUND_SERVICE_MEDIA_PROJECTION` | Record action | User consent and foreground-service requirements apply |
| Active media sessions | Notification Listener access | Music Player settings | Access is optional and user-controlled |
| Flashlight | `CameraManager` | When flashlight is toggled | Device/camera capability and camera-in-use failures are handled |
| System brightness | Android WRITE_SETTINGS special access | Brightness adjustment | AURA does not silently grant this access |
| Notifications | Android foreground-service/notification behavior | OS-controlled | Ordinary `POST_NOTIFICATIONS` is not added solely for the overlay |

AURA FLOAT does not use Accessibility Service to bypass overlay restrictions and does not claim that Shizuku grants overlay or MediaProjection access.
