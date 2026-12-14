#!/usr/bin/env bash
set -euo pipefail
umask 077
cd "$RUNNER_TEMP"
key="$RUNNER_TEMP/afilishop-preview.p12"
cert="$RUNNER_TEMP/afilishop-preview.der"
trap 'rm -f "$key"' EXIT
gh release download android-preview-signing-key --repo "$GITHUB_REPOSITORY" \
  --pattern afilishop-preview.p12 --output "$key"
echo 'b8ce8fc3d59e8fda6475fbd4303ea23b34a09f035ecc38f9eddc50c8710b9cc6  afilishop-preview.p12' | sha256sum --check
keytool -exportcert -keystore "$key" -alias afilishop-preview \
  -storepass afilishop-preview -file "$cert"
openssl x509 -inform DER -in "$cert" -checkend 0 -noout
{
  echo 'AfiliShop preview (com.afilishop.app.debug)'
  openssl x509 -inform DER -in "$cert" -noout -fingerprint -sha1
  openssl x509 -inform DER -in "$cert" -noout -fingerprint -sha256
} | tee -a "$GITHUB_STEP_SUMMARY"
if [[ "${1:-}" == "--sign-preview" ]]; then
  echo "AFILISHOP_PREVIEW_KEYSTORE_PATH=$key" >> "$GITHUB_ENV"
  trap - EXIT
fi
