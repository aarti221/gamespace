# NEXOS 2.0.0-beta.13 — test report

## Static/unit validation completed

- `AuraCalculator` compiled independently with Kotlin compiler.
- Manual calculator smoke cases passed:
  - `2+3*4` → `14`
  - `(2+3)*4` → `20`
  - `10/4` → `2.5`
  - `-2*3` → `-6`
  - `7/0` → `Error`
- Added `AuraCalculatorTest` for precedence, parentheses, decimals and safe failure.

## Android build validation

The project uses the supplied Gradle wrapper and requests Gradle 8.9. This environment could not resolve `services.gradle.org`, so a full Android Gradle build could not be executed here. No APK is claimed as verified.

## Device validation still required

- Overlay permission grant/revocation
- Landscape and portrait overlay positioning
- Multiple simultaneous windows
- Dragging and minimized-window restoration
- Game touch interaction outside window bounds
- Flashlight capability on devices with and without a torch
- Android 13/14/15/16 device behavior
- Foreground-service policy and Play distribution review

## Important QA rule

Unsupported metrics or system controls are represented as unavailable or removed from the UI. The build does not substitute random FPS/GPU values or claim CPU/GPU optimization that it cannot actually apply.
