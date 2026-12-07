# Test report — NEXOS 2.0.0-beta.4

## Source checks
- Version metadata set to `2.0.0-beta.4` / version code `14`.
- Overlay service source updated for drag positioning, compact/expanded HUD behavior, periodic telemetry refresh, and display-settings handoff.
- Existing overlay permission gate and service declaration retained.

## Not verified in this environment
- Gradle compilation and APK packaging have not been run.
- Runtime overlay behavior must be tested on a physical Android device, including Android 14+ foreground-service policy behavior and OEM background restrictions.
- Thermal status availability varies by Android version and device.
- Overlay permission must be granted manually by the user.

## Safety and capability notes
- The overlay does not overclock hardware, modify thermal protections, or claim FPS gains.
- Display shortcut opens Android system display settings; it does not alter settings automatically.
