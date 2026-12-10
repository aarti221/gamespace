# NEXOS beta.20 Release Signing

NEXOS beta.20 is configured to use a private release keystore supplied by the owner at build time. The keystore and passwords are intentionally **not included** in this project archive.

## 1. Generate your private key locally

On your own PC/Termux/Linux shell:

```bash
export NEXOS_KEYSTORE_PASSWORD='YOUR_PRIVATE_STORE_PASSWORD'
export NEXOS_KEY_PASSWORD='YOUR_PRIVATE_KEY_PASSWORD'
export NEXOS_KEY_ALIAS='nexos-release'
./scripts/generate_nexos_release_key.sh nexos-beta20-release.keystore
```

Keep `nexos-beta20-release.keystore` somewhere private. Do not upload it to GitHub or send it to anyone.

## 2. Configure the release build

```bash
export ANDROID_KEYSTORE_FILE="$PWD/nexos-beta20-release.keystore"
export ANDROID_KEYSTORE_PASSWORD="$NEXOS_KEYSTORE_PASSWORD"
export ANDROID_KEY_ALIAS="$NEXOS_KEY_ALIAS"
export ANDROID_KEY_PASSWORD="$NEXOS_KEY_PASSWORD"
```

Then build:

```bash
./gradlew clean assembleRelease
```

The release build requires the signing environment and will not silently produce an unsigned release.

## 3. Verify the signature

```bash
apksigner verify --verbose app/build/outputs/apk/release/app-release.apk
keytool -printcert -jarfile app/build/outputs/apk/release/app-release.apk
```

Record the SHA-256 certificate fingerprint. Future NEXOS updates intended as Android updates must use the same signing identity, unless a controlled signing-key migration is used.

## Security

The private key is the proof of control over the Android signing identity. Anyone who obtains both the keystore and its password can potentially sign packages with that identity. Keep both secret and make encrypted backups.
