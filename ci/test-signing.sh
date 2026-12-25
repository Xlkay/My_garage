#!/usr/bin/env bash
# Only run in an isolated checkout. No real signing credentials or deliverables.
set -eu
if [[ -n "${CM_BUILD_ID:-}${CM_KEYSTORE_PATH:-}" || -d build-artifacts/signed-test ]]; then
    echo "Signing checks require a clean test workspace." >&2
    exit 1
fi
old="${1:?Path to the 4.1 checkout is required}"
export GARAGE_GRADLE="${GARAGE_GRADLE:-$(command -v gradle)}"
temp="$(mktemp -d)"
trap 'rm -rf "$temp" build-artifacts/signed-test' EXIT
export CM_BUILD_ID=signing-test
export GARAGE_CERT_CACHE="$temp/public"
export PROJECT_BUILD_NUMBER=50
if bash ci/build.sh debug >"$temp/debug.log" 2>&1 || bash ci/build.sh >"$temp/missing.log" 2>&1; then
    echo 'A Codemagic build must require a stored signing identity.' >&2
    exit 1
fi
grep -q 'Codemagic must sign' "$temp/debug.log"
grep -q 'Configure the Android signing identity' "$temp/missing.log"
export CM_KEY_ALIAS=fixture
export CM_KEYSTORE_PASSWORD="$(python3 -c 'import secrets; print(secrets.token_hex(16))')"
export CM_KEY_PASSWORD="$CM_KEYSTORE_PASSWORD"
test_key() {
    export CM_KEYSTORE_PATH="$temp/$1.jks"
    keytool -genkeypair -storetype JKS -keystore "$CM_KEYSTORE_PATH" -alias "$CM_KEY_ALIAS" \
        -storepass:env CM_KEYSTORE_PASSWORD -keypass:env CM_KEY_PASSWORD \
        -dname "CN=Temporary emulator test" -keyalg RSA -keysize 2048 -validity 5 -noprompt
}
test_key first
"$GARAGE_GRADLE" -p "$old" -Ppreview :app:assembleRelease
export GARAGE_PREVIOUS_APK="$old/app/build/outputs/apk/release/app-release.apk"
export PROJECT_BUILD_NUMBER=51
bash ci/build.sh release
cp build-artifacts/signed-test/*-Test-Signed.apk "$temp/first.apk"
export GARAGE_PREVIOUS_APK="$temp/first.apk"
export PROJECT_BUILD_NUMBER=52
bash ci/build.sh release
unset GARAGE_PREVIOUS_APK
test_key second
if PROJECT_BUILD_NUMBER=53 bash ci/build.sh release >"$temp/changed.log" 2>&1; then
    echo 'A changed signing key was accepted.' >&2
    exit 1
fi
grep -F 'signer differs from the previous signed Codemagic build' "$temp/changed.log"
test -z "$(ls -A build-artifacts/signed-test)"
echo 'PASS: same-key updates accepted. Missing, debug and changed signing keys rejected.'
