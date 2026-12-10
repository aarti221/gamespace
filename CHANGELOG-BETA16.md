# NEXOS 2.0.0-beta.16

Merged milestone: planned Beta 17 + Beta 18.

- Added AURA workspace definitions: Minimal, Monitor, Utility, Full.
- Added adaptive device/layout capability model.
- Added density, display-size and refresh-rate aware sizing helpers.
- Added reduced-motion recommendation based on device characteristics.
- Kept capability-first behavior: unsupported controls are not represented as working actions.
- Beta 16 is intended to be the final feature-compression beta before release-candidate hardening.

### Realtime FPS Counter
- Added an optional FPS switch to the left AURA FLOAT launcher.
- Added a small draggable FPS pill overlay that can be turned on/off by the player.
- Uses SurfaceFlinger timestats through verified Shizuku access for a real measurement when supported.
- Does not fabricate or estimate FPS; unsupported devices show `FPS —` / `Unavailable`.
- Timestats are enabled only while the FPS monitor is active and are disabled when it is turned off or the overlay service stops.
