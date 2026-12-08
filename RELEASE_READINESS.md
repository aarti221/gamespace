# Beta.13 release readiness

**Status: NOT READY / NOT FULLY VERIFIED**

## Completed in source
- [x] Incremental beta.12 → beta.13 implementation.
- [x] AURA FLOAT overlay architecture.
- [x] Seven mini-apps plus launcher and HUD.
- [x] Persistence and shared telemetry.
- [x] Permission-aware screenshot/recording/media/brightness/flashlight paths.
- [x] Unit-test sources and pure Kotlin smoke validation.
- [x] Documentation and version metadata.

## Release blockers
1. Android Gradle compilation, JUnit, lint and APK packaging could not execute because Gradle 8.9 is not locally available and `services.gradle.org` is unreachable in the current environment.
2. Physical-device overlay and MediaProjection QA has not been executed in this environment.
3. The supplied archive did not include the separate visual reference image, so exact pixel-level visual comparison remains to be performed against the actual reference.
4. Android distribution review is required for `SYSTEM_ALERT_WINDOW`, special-use foreground service, `FOREGROUND_SERVICE_MEDIA_PROJECTION`, notification-listener access, `QUERY_ALL_PACKAGES` and `REQUEST_INSTALL_PACKAGES`.

## Known limitations
- Exact universal game FPS, CPU utilization and GPU utilization remain unavailable and are never fabricated.
- Overlay windows consume touches within their own bounds.
- Active media controls require user-granted notification-listener access.
- Screenshot and recording require explicit MediaProjection consent.
- Brightness writes require Android WRITE_SETTINGS access.
- Flashlight depends on device camera hardware and current camera availability.
- OEM battery management may terminate foreground/background work despite correct service code.

A release build should only be declared after the Gradle build, unit tests, lint and physical-device validation pass in a network-enabled Android environment.
