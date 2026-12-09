# Changelog

## 2.0.0-beta.13 — AURA FLOAT

### Changed
- Reoriented the product toward a real Android game manager instead of a cosmetic game-booster dashboard.
- Removed primary UI emphasis on non-working optimizer controls and unsupported telemetry.
- Reworked the home experience around Games, Sessions and AURA FLOAT.
- Added a compact in-game floating environment with independent windows.

### Added
- AURA FLOAT launcher and compact performance HUD.
- Floating Performance, Calculator, Quick Notes, Timer, Device Info and Quick Tools windows.
- Persistent window positions and sizes.
- Safe calculator parser.
- Local note autosave.
- Real battery, RAM, temperature and display telemetry.
- Flashlight control through CameraManager when supported.
- Android display-settings shortcut.

### Removed from AURA UI
- Fake/placeholder FPS and GPU controls.
- Claims of hidden CPU/GPU optimization.
- Unsupported background-process cleanup controls.
- Unsupported universal OEM Game Mode controls.
- Screen-capture/media controls until their complete permission/session flows are integrated.

### Honest limitations
- Exact game FPS and GPU utilization remain unavailable through universal public Android APIs for third-party apps.
- Full Android build verification was blocked in the development environment because Gradle 8.9 could not be downloaded from services.gradle.org.
