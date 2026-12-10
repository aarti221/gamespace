# NEXOS 2.0.0-beta.17

## Universal Gaming Profile
- Added a universal gaming profile for every game.
- NEXOS continues to work normally without Shizuku.
- When Shizuku is actually connected and authorized, the privileged optimization layer becomes available.
- Added real Optimize flow: diagnosis of RAM, thermal state, battery temperature, refresh rate, overlay readiness and Android Game Mode availability.
- Applies only reversible, device-supported operations; unsupported operations are reported as skipped.
- Added Android Game Mode performance request through verified Shizuku access where the device exposes it.
- Restores standard game mode when the gaming session ends.

## Smart RAM Guard
- NEXOS stays running so AURA FLOAT and monitoring remain available.
- Optional Smart RAM Guard activates only with verified Shizuku access.
- At 90%+ RAM use it looks for stale third-party apps using Usage Access data and may force-stop up to eight eligible packages.
- Protects NEXOS, the active game and the default launcher.
- If Usage Access is unavailable, NEXOS does not guess or kill apps.

## Gaming session lifecycle
- Launching a game from the command center starts the tracked session.
- The Universal Gaming Guard stays alive in the background while gaming.
- Ending/switching sessions restores the game profile where supported.
- AURA FLOAT remains available; optimization does not shut NEXOS down.

## Truthfulness and safety
- No fake FPS or percentage performance claims.
- No arbitrary Shizuku commands.
- No CPU/GPU frequency claims unless Android/OEM actually exposes a supported control.
- Thermal protection remains independent and higher priority than performance optimization.
