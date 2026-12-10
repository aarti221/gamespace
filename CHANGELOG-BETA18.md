# NEXOS 2.0.0-beta.18

## In-game Game Manager
- Added a compact left-edge NEXOS Game Manager handle that appears when a game is launched while overlay permission is available.
- Swipe right on the handle to open the full in-game manager; swipe left or press close to collapse it.
- Added real-time telemetry using the existing NEXOS performance provider; unavailable metrics remain unavailable instead of being fabricated.
- Added quick access to Performance, Notes, Calculator, Timer, Device Info and real Android tools.
- Kept AURA FLOAT windows available without replacing the game surface.

## Turbo launch experience
- Added a short NEXOS Turbo Game Mode launch animation.
- Added an original locally bundled turbo/fan-style whoosh sound; no external audio service is required.
- The intro overlay is non-touchable so it does not steal game input.

## Integration
- Game launching starts AURA FLOAT first when overlay permission is already granted, then launches the selected game after a short handoff delay.
- Existing Universal Gaming Profile, Universal Gaming Guard, FPS counter, Smart RAM Guard, Thermal Guard, Shizuku and the fixed Update Center are preserved from beta.17.
- No fake overclocking, FPS or hardware-control claims were added.
