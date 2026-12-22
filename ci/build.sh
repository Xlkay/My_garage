#!/usr/bin/env bash
# Invoked from the repository root, on macOS or Linux with JDK 17.
set -eu
variant="${1:-debug}"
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

mkdir -p build-artifacts
verify_and_copy() {
    local input="$1" name="$2" package="$3"
    local dest="build-artifacts/$name"
    "$tools/apksigner" verify --print-certs "$input" > "$tmp/signature.txt"
    "$tools/aapt2" dump badging "$input" > "$tmp/package.txt"
    grep -F "package: name='$package' versionCode='40' versionName='4.0'" "$tmp/package.txt"
    cp "$input" "$dest.apk"
    {
        grep 'SHA-256 digest:' "$tmp/signature.txt"
        shasum -a 256 "$dest.apk"
    } > "$dest.txt"
}

if [[ "$variant" == release ]]; then
    "$GARAGE_GRADLE" --stacktrace :app:assembleRelease
    verify_and_copy app/build/outputs/apk/release/app-release.apk My-Garage-4.0-Signed com.mygarage.app
else
    "$GARAGE_GRADLE" --stacktrace :app:assembleDebug
    verify_and_copy app/build/outputs/apk/debug/app-debug.apk My-Garage-4.0 com.mygarage.app
    "$GARAGE_GRADLE" --stacktrace -Ppreview :app:assembleDebug
    verify_and_copy app/build/outputs/apk/debug/app-debug.apk My-Garage-4.0-Preview com.mygarage.app.preview
fi
