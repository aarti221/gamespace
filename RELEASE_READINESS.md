# NEXOS 2.0.0 Stable — Release Readiness

**Current assessment: NOT READY / NOT VERIFIED.** Beta.12 is not stable.

## Checklist

- [x] Complete beta.11 source archive opened and inspected
- [x] Major feature source areas reviewed
- [x] Version set to `2.0.0-beta.12` / code `22`
- [x] Existing app identity and persisted data formats preserved
- [x] Shizuku false-positive connection reporting removed
- [x] Update version comparison corrected and regression tests added
- [x] README and CHANGELOG updated
- [x] TEST_REPORT updated with actual execution status
- [x] Stable release notes draft prepared
- [ ] All major features runtime-reviewed on supported devices
- [ ] No known critical crashes
- [ ] No unresolved release-blocking bugs
- [ ] Permissions reviewed against final distribution policy
- [ ] Session start/switch/stop/recovery verified on device
- [ ] Overlay permission, foreground service and cleanup verified
- [ ] Analytics calculations executed in JUnit and checked against fixtures
- [ ] Profile persistence verified across process death
- [ ] Upgrade from beta.11 verified without data loss
- [ ] UI, navigation, back behavior and small-screen layouts reviewed
- [ ] JUnit tests passed
- [ ] Android lint passed
- [ ] Debug APK assembled and installed
- [ ] Release APK assembled, signed and verified
- [ ] GitHub Actions build run verified
- [ ] Documentation reflects final tested behavior
- [ ] Known limitations disclosed in release notes

## Remaining issues by severity

### Critical — blocks stable release

1. Android Gradle compilation, JUnit, lint and APK assembly are unverified because Gradle 8.9 could not be downloaded in this environment.
2. No signed release APK, installation test or beta.11 in-place upgrade test exists for beta.12.

### Major — resolve before stable or explicitly remove from stable scope

1. Physical-device verification is required for overlay lifecycle, notification/foreground-service behavior, session persistence/recovery, app discovery, permission denial/revocation and small-screen UI.
2. Shizuku binder/API integration is not implemented. If privileged Shizuku features are a required product capability, implement and test them before stable. Otherwise remove any remaining product messaging that implies they are available.
3. Review `QUERY_ALL_PACKAGES` and `REQUEST_INSTALL_PACKAGES` against the intended app-store distribution policy and document the justification/availability.

### Minor — may be deferred with clear disclosure

1. In-app update server/feed is not configured.
2. Exact FPS/GPU/CPU telemetry remains unavailable and must continue to be labelled unavailable.
3. Session battery/thermal analytics are boundary samples, not continuous graphs.

## Sign-off

Stable release approval must be withheld until all Critical issues are closed and Major issues are either resolved or formally removed from stable scope. A source ZIP integrity check alone is not release verification.
