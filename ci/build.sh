#!/usr/bin/env bash
# Invoked from the repository root, on macOS or Linux with JDK 17.
set -eu
variant="${1:-debug}"
target="${2:-preview}"
case "$target" in
    preview) package=com.mygarage.app.preview; channel=Update; flags=(-Ppreview) ;;
    main) package=com.mygarage.app; channel=Main-Update; flags=(-PmainBuild) ;;
    *) echo "Expected preview or main" >&2; exit 2 ;;
esac
version="$(sed -n 's/^garageVersion=//p' gradle.properties)"
release="$(sed -n 's/^garageRelease=//p' gradle.properties)"
serial="${PROJECT_BUILD_NUMBER:-0}"
[[ "$release" =~ ^[1-9][0-9]*$ && "$serial" =~ ^[0-9]+$ && -n "$version" ]] || exit 2
code=$((release * 100000 + 10#$serial))
case "$variant" in
    release)
        : "${CM_KEYSTORE_PATH:?Configure android_signing my_garage in Codemagic}"
        : "${CM_KEYSTORE_PASSWORD:?Missing keystore password}"
        : "${CM_KEY_ALIAS:?Missing signing alias}"
        : "${CM_KEY_PASSWORD:?Missing signing password}"
        test -f "$CM_KEYSTORE_PATH" ;;
    debug) ;;
    *) echo "Expected debug or release" >&2; exit 2 ;;
esac

export ANDROID_HOME="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Library/Android/sdk}}"
tools="$ANDROID_HOME/build-tools/35.0.0"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
if [[ ! -f "$ANDROID_HOME/platforms/android-35/android.jar" || ! -x "$tools/apksigner" ]]; then
    manager="${ANDROID_HOME}/cmdline-tools/latest/bin/sdkmanager"
    if [[ ! -x "$manager" ]]; then
        manager="$(command -v sdkmanager || true)"
    fi
    if [[ ! -x "$manager" ]]; then
        os=linux
        if [[ "$(uname -s)" == Darwin ]]; then os=mac; fi
        curl -fsSL --retry 3 "https://dl.google.com/android/repository/commandlinetools-${os}-11076708_latest.zip" -o "$tmp/tools.zip"
        unzip -q "$tmp/tools.zip" -d "$tmp"
        manager="$tmp/cmdline-tools/bin/sdkmanager"
    fi
    mkdir -p "$ANDROID_HOME"
    if [[ -n "${CM_BUILD_ID:-}" ]]; then
        yes | "$manager" --sdk_root="$ANDROID_HOME" --licenses >/dev/null
    fi
    "$manager" --sdk_root="$ANDROID_HOME" "platforms;android-35" "build-tools;35.0.0" "platform-tools"
fi

if [[ -z "${GARAGE_GRADLE:-}" ]]; then
    curl -fsSL --retry 3 https://services.gradle.org/distributions/gradle-8.9-bin.zip -o "$tmp/gradle.zip"
    (cd "$tmp" && echo "d725d707bfabd4dfdc958c624003b3c80accc03f7037b5122c4b1d0ef15cecab  gradle.zip" | shasum -a 256 -c -)
    unzip -q "$tmp/gradle.zip" -d "$tmp"
    GARAGE_GRADLE="$tmp/gradle-8.9/bin/gradle"
fi

# Each workflow produces only the update for its specific installed application.
out="build-artifacts/$target-$variant"
mkdir -p "$out"
if [[ "$variant" == release ]]; then
    task=assembleRelease
else
    task=assembleDebug
fi
"$GARAGE_GRADLE" --stacktrace "${flags[@]}" ":app:$task"
apk="app/build/outputs/apk/$variant/app-$variant.apk"
"$tools/apksigner" verify --print-certs "$apk" > "$tmp/signature.txt"
"$tools/aapt2" dump badging "$apk" > "$tmp/package.txt"
grep -F "package: name='$package' versionCode='$code' versionName='$version'" "$tmp/package.txt"
grep -F "application-label:'My Garage $version" "$tmp/package.txt"

# Optionally pin the public certificate fingerprint in Codemagic to reject a changed signer.
certificate="$(awk '/Signer #1 certificate SHA-256 digest:/ {print $NF; exit}' "$tmp/signature.txt")"
test -n "$certificate"
echo "Signer SHA-256 $certificate"
if [[ "$target" == preview ]]; then
    pin="${GARAGE_PREVIEW_CERT_SHA256:-}"
else
    pin="${GARAGE_MAIN_CERT_SHA256:-}"
fi
if [[ -n "$pin" ]]; then
    expected="$(printf '%s' "$pin" | tr -d '[:space:]:' | tr '[:upper:]' '[:lower:]')"
    if [[ "$certificate" != "$expected" ]]; then
        echo "Wrong signing certificate. Keep the installed app and build with its original key." >&2
        exit 1
    fi
fi
dest="$out/My-Garage-$version-$channel.apk"
cp "$apk" "$dest"
shasum -a 256 "$dest"
