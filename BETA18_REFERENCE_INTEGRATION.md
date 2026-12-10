# NEXOS Beta 18 — Reference Design Integration

The uploaded `NexusTurboAndroid` project was reviewed as a UI/overlay reference. Its application identity (`com.nexusturbo.app`, Nexus Turbo) was not copied into NEXOS.

## Ported into NEXOS
- Minimal left-edge in-game handle inspired by the reference edge capsule.
- Horizontal swipe from the left edge to expand the NEXOS Game Manager.
- Horizontal swipe back / close to collapse the manager.
- Dark glass-style manager with NEXOS branding.
- Live telemetry strip using NEXOS's existing real telemetry providers.
- Performance entry point and compact quick-tool grid.
- Existing NEXOS AURA FLOAT windows remain the actual tool implementations.
- NEXOS Game Mode launch animation and local turbo/fan-style whoosh remain local-only.
- Game launch path starts AURA FLOAT before the game, so the handle is ready as the game appears.

## Intentionally not copied
The reference contains labels such as GPU overclock, guaranteed FPS capability, 1000 Hz touch polling and network prioritization. NEXOS does not expose those as real controls unless Android/device APIs actually support them. Unsupported telemetry remains unavailable rather than being fabricated.

## Branding
- Product name: **NEXOS**
- Package: `com.nexos.app`
- Beta base: `2.0.0-beta.18`

## Beta 19 real-time monitoring update
- Main NEXOS UI now includes a continuously refreshed real-time monitoring card.
- CPU utilization is sampled from `/proc/stat` deltas when readable.
- RAM, battery, battery temperature, thermal status and display refresh rate use live Android/device state.
- Game FPS is displayed only from the verified NEXOS SurfaceFlinger/Shizuku provider.
- Frame time is calculated only from an actual measured FPS value.
- GPU utilization remains explicitly unavailable when the device does not expose a supported source.
- No synthetic graphs, random telemetry, fake clocks, fake temperatures or claimed hardware clocks are introduced.

## Beta 19
- Product name: **NEXOS**
- Package: `com.nexos.app`
- Version: `2.0.0-beta.19`
- Version code: `29`
