#!/usr/bin/env bash
# Verify the actual APK before it can be included in Codemagic's artifacts.
set -eu
apk="$1"
version="$2"
code="$3"
tools="${ANDROID_HOME:?}/build-tools/35.0.0"
dir="$(mktemp -d)"
trap 'rm -rf "$dir"' EXIT
fail() { echo "Update rejected: $*" >&2; exit 1; }

read_package() {
    local input="$1" output="$2"
    "$tools/apksigner" verify --print-certs "$input" > "$output.cert"
    "$tools/aapt2" dump badging "$input" > "$output.meta"
    grep -q "^package: name='com[.]mygarage[.]app[.]preview' " "$output.meta" || fail "wrong application ID"
    grep -q "^launchable-activity: name='com[.]mygarage[.]app[.]MainActivity' " "$output.meta" || fail "wrong launcher"
    [[ "$(grep -c '^launchable-activity:' "$output.meta")" = 1 ]] || fail "extra launcher"
    [[ "$(grep -c '^Signer #[0-9]* certificate SHA-256 digest:' "$output.cert")" = 1 ]] || fail "unexpected signer count"
    awk '/^Signer #1 certificate SHA-256 digest:/ {print $NF}' "$output.cert"
}
verify_signer() {
    local expected
    expected="$(printf '%s' "$1" | tr -d '[:space:]:' | tr '[:upper:]' '[:lower:]')"
    [[ "$expected" = "$actual" ]] || fail "signer differs from $2. Keep the installed app. Use the original signing key."
}

# Run the checks outside command substitution so set -e also works on macOS Bash.
read_package "$apk" "$dir/new" > "$dir/signer"
actual="$(cat "$dir/signer")"
[[ "$actual" =~ ^[0-9a-f]{64}$ ]] || fail "missing signing certificate"
grep -F "package: name='com.mygarage.app.preview' versionCode='$code' versionName='$version'" "$dir/new.meta" || fail "unexpected version"
grep -Fx "application-label:'My Garage $version Тест'" "$dir/new.meta" || fail "unexpected launcher label"
[[ "$code" -gt 4199999 ]] || fail "not newer than 4.1"
echo "Signer SHA-256 $actual"

if [[ -n "${GARAGE_PREVIOUS_APK:-}" ]]; then
    read_package "$GARAGE_PREVIOUS_APK" "$dir/old" > "$dir/previous-signer"
    verify_signer "$(cat "$dir/previous-signer")" 'the previous APK'
    previous="$(sed -n "s/^package: .* versionCode='\([0-9]*\)'.*/\1/p" "$dir/old.meta")"
    [[ "$previous" =~ ^[0-9]+$ && "$code" -gt "$previous" ]] || fail "not newer than the previous APK"
    echo "Upgrade verified: $previous -> $code, identical signer, package and launcher."
fi
if [[ -n "${GARAGE_PREVIEW_CERT_SHA256:-}" ]]; then
    verify_signer "$GARAGE_PREVIEW_CERT_SHA256" 'GARAGE_PREVIEW_CERT_SHA256'
fi
# Persist only the PUBLIC certificate fingerprint. Never cache a signing key.
if [[ -n "${GARAGE_CERT_CACHE:-}" ]]; then
    mkdir -p "$GARAGE_CERT_CACHE"
    fingerprint="$GARAGE_CERT_CACHE/test.sha256"
    if [[ -f "$fingerprint" ]]; then
        verify_signer "$(cat "$fingerprint")" 'the previous signed Codemagic build'
    else
        printf '%s\n' "$actual" > "$fingerprint"
        if [[ -z "${GARAGE_PREVIOUS_APK:-}${GARAGE_PREVIEW_CERT_SHA256:-}" ]]; then
            echo "First release fingerprint recorded. This does not prove compatibility with the 4.1 installation."
        fi
    fi
fi
