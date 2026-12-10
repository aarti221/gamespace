#!/usr/bin/env bash
set -euo pipefail

KEYSTORE="${1:-nexos-beta20-release.keystore}"
ALIAS="${NEXOS_KEY_ALIAS:-nexos-release}"

if [[ -z "${NEXOS_KEYSTORE_PASSWORD:-}" || -z "${NEXOS_KEY_PASSWORD:-}" ]]; then
  echo "Set NEXOS_KEYSTORE_PASSWORD and NEXOS_KEY_PASSWORD before running this script." >&2
  exit 1
fi

if [[ -e "$KEYSTORE" ]]; then
  echo "Refusing to overwrite existing keystore: $KEYSTORE" >&2
  exit 1
fi

keytool -genkeypair \
  -v \
  -keystore "$KEYSTORE" \
  -storepass "$NEXOS_KEYSTORE_PASSWORD" \
  -alias "$ALIAS" \
  -keypass "$NEXOS_KEY_PASSWORD" \
  -keyalg RSA \
  -keysize 4096 \
  -validity 10000 \
  -dname "CN=NEXOS Release, OU=NEXOS, O=NEXOS, L=Unknown, ST=Unknown, C=IN"

echo
echo "Keystore created: $KEYSTORE"
echo "Alias: $ALIAS"
echo "IMPORTANT: back up this keystore and passwords privately. Never commit them to GitHub."
echo
echo "SHA-256 certificate fingerprint:"
keytool -list -v -keystore "$KEYSTORE" -storepass "$NEXOS_KEYSTORE_PASSWORD" -alias "$ALIAS" | awk '/SHA256:/{print; exit}'
