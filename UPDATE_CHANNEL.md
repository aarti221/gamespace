# NEXOS Update Channel

## What was fixed
- Network update checks are no longer executed on the Android main thread.
- APK downloads run off the main thread and use a temporary `.part` file before replacing the destination.
- HTTPS URLs are parsed and validated instead of using a simple string prefix.
- The release manifest now validates channel, version, versionCode, download URL, and SHA-256.
- Version/versionCode inconsistencies are rejected instead of offering a potentially invalid update.
- APK signing certificate verification works on Android 8/9 as well as Android 10+.
- The UI now exposes Stable/Beta channel selection.
- Install permission is only requested when it is actually missing.
- Update history records the selected channel.

## Release configuration
Set the Gradle project property `updateManifestUrl` when building a release. The value is compiled into `BuildConfig.UPDATE_MANIFEST_URL`.

Example:
`./gradlew assembleRelease -PupdateManifestUrl=https://YOUR-DOMAIN.example/nexos/update.json`

The endpoint must be HTTPS and return JSON like:

```json
{
  "channel": "beta",
  "versionName": "2.0.0-beta.18",
  "versionCode": 28,
  "changelog": "Bug fixes and stability improvements",
  "downloadUrl": "https://YOUR-DOMAIN.example/nexos/NEXOS-2.0.0-beta.18.apk",
  "sha256": "64-character-lowercase-or-uppercase-sha256",
  "releaseNotesUrl": "https://YOUR-DOMAIN.example/nexos/beta-18-notes.html",
  "publishedAt": "2026-12-10T00:00:00Z"
}
```

The APK must be signed with the same signing certificate as the installed NEXOS APK. Android's package installer remains responsible for the final installation confirmation.

## Important
The source tree cannot invent a real public release server. If `updateManifestUrl` is left empty, the app correctly reports **No update server configured** instead of silently failing.
