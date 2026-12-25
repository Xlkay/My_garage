#!/usr/bin/env bash
# Invoked from the repository root, on macOS or Linux with JDK 17.
set -eu
# Only the 4.1 Test application is built here. Reject obsolete Main commands.
if [[ "${2:-preview}" != preview || $# -gt 2 ]]; then
    echo "This branch updates My Garage Test only." >&2
    exit 2
fi
variant="${1:-auto}"
if [[ "$variant" = auto ]]; then
    if [[ -n "${CM_KEYSTORE_PATH:-}" ]]; then variant=release; else variant=debug; fi
fi
version="$(sed -n 's/^garageVersion=//p' gradle.properties)"
release="$(sed -n 's/^garageRelease=//p' gradle.properties)"
serial="${PROJECT_BUILD_NUMBER:-0}"
[[ "$release" =~ ^[1-9][0-9]*$ && "$serial" =~ ^[0-9]+$ && "$version" =~ ^[0-9]+([.][0-9]+)+$ ]] || exit 2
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

# Never publish an APK from another identity, build type, or a previous run.
out="build-artifacts/test-update"
dest="$out/My-Garage-$version-Test-Update.apk"
mkdir -p "$out"
rm -f "$out"/My-Garage-*-Test-Update.apk
if [[ "$variant" == release ]]; then
    task=assembleRelease
else
    task=assembleDebug
fi
"$GARAGE_GRADLE" --stacktrace ":app:$task"
apk="app/build/outputs/apk/$variant/app-$variant.apk"
bash ci/verify-update.sh "$apk" "$version" "$code"
cp "$apk" "$dest"
shasum -a 256 "$dest"
