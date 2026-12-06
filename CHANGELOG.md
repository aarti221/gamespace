# Changelog

## 0.2.0 — Smart Game Library

Date: 2026-12-06

### Added

- Complete Game Library on the Library tab:
  - Launchable app discovery via Android package metadata, respecting Android 11+ package visibility, scanning off the main thread.
  - Library persistence locally (SharedPreferences) for favorites, game classification, removal and added timestamps.
  - Filters: All apps / My games / Favorites.
  - Search across library entries.
  - Sorting by name and by recently added.
  - Game details screen (status, added date, classification, favorite state, launch, remove).
- Remove from library action that does not uninstall the application.

### Changed

- Library screens now scroll vertically via a scrollable column.
- Optimizer "Extreme" profile is now safety-gated and not selectable.
- Settings switches (haptic feedback, reduced motion) now persist.

### Fixed

- Library error state is cleared on a successful refresh.
- Entries for apps that are no longer installed are pruned as stale.

### Limitations

- GPU utilization, exact FPS, frame pacing, CPU sampling and thermal-aware execution remain unavailable or unverified in this build.
- Shizuku, floating overlay, signed update manager and session history remain not integrated.
- App icons are rendered via initial tiles pending a dedicated icon-loading component.

## 0.1.0 — Foundation

- Initial clean foundation: Compose navigation shell, Home snapshot, Library discovery/search/launch, Monitor availability states, Optimizer profile storage, Settings shell.

## 2026-12-06 — Repo transfer

- Project source transferred into the `gamespace` GitHub repository.
- `Nexos-Foundation-0.2.0.zip` delivered as the complete updated project archive.
