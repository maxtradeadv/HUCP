#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")"

GRADLE_BIN="${GRADLE_BIN:-./gradlew}"
"$GRADLE_BIN" --no-daemon :app:assembleDebug
cp app/build/outputs/apk/debug/app-debug.apk ../CM390.apk

SDK_ROOT="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
if [ -n "$SDK_ROOT" ] && [ -x "$SDK_ROOT/build-tools/34.0.0/apksigner" ]; then
  "$SDK_ROOT/build-tools/34.0.0/apksigner" verify --min-sdk-version 21 --verbose ../CM390.apk
elif command -v apksigner >/dev/null; then
  apksigner verify --min-sdk-version 21 --verbose ../CM390.apk
else
  echo "APK dibuat, tetapi apksigner tidak tersedia untuk verifikasi." >&2
  exit 1
fi
