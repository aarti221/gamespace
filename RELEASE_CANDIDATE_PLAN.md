# NEXOS release-candidate plan

Beta 15 merges the previously planned Game Profiles and Session Intelligence milestones.
Beta 16 merges AURA Workspaces and the Adaptive Device Engine.

After beta 16, avoid adding large new feature surfaces. Enter RC hardening:

- real-device testing across Android 13/14/15/16 where available
- OEM overlay/foreground-service compatibility
- Shizuku permission recovery
- Accessibility enable/disable recovery
- thermal emergency recovery and false-positive testing
- overlay lifecycle and process-death recovery
- memory/leak testing with all floating windows open
- portrait/landscape and cutout testing
- battery and long-session tests
- permission revocation tests
- calculator/timer/notes persistence tests
- final documentation and known-limitations audit
- release signing and reproducible build verification
