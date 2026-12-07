# Test report — NEXOS 2.0.0-beta.5

## Source changes
- Version metadata: `2.0.0-beta.5`, version code `15`.
- Added Insights navigation destination.
- Analytics are derived from the existing locally persisted gaming-session records.
- Device health values are read from Android BatteryManager, ActivityManager and PowerManager APIs.
- Recommendations are informational only; they do not change system settings.

## Not verified
- Gradle compilation and APK packaging have not been run in this environment.
- No physical-device runtime test has been performed.
- Session totals only include sessions recorded by Nexos; interrupted active sessions are not counted as completed.
- Battery, RAM and thermal values vary by device and Android version.

## Capability honesty
- No synthetic FPS, GPU utilization or CPU utilization values are produced.
- Recommendations do not claim measured performance improvements.
