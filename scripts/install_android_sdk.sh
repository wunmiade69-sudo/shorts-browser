#!/usr/bin/env bash
# Provision the Android SDK without Node.js or assumptions about runner PATH.
set -euo pipefail

SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-$HOME/android-sdk}}"
export ANDROID_SDK_ROOT="$SDK" ANDROID_HOME="$SDK"
TOOLS="$SDK/cmdline-tools/latest/bin/sdkmanager"
mkdir -p "$SDK/cmdline-tools"
if [[ ! -x "$TOOLS" ]]; then
  echo 'Installing pinned Android SDK command-line tools...'
  archive="$(mktemp -t android-cmdline-XXXXXX.zip)"
  stage="$(mktemp -d -t android-cmdline-XXXXXX)"
  curl --fail --location --retry 3 --retry-delay 3 --connect-timeout 30 \
    'https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip' \
    --output "$archive"
  unzip -q "$archive" -d "$stage"
  test -f "$stage/cmdline-tools/bin/sdkmanager"
  rm -rf "$SDK/cmdline-tools/latest"
  mv "$stage/cmdline-tools" "$SDK/cmdline-tools/latest"
  rm -f "$archive"
  rm -rf "$stage"
fi
if [[ ! -x "$TOOLS" ]]; then
  echo "Missing Android sdkmanager: $TOOLS" >&2
  exit 1
fi
"$TOOLS" --version
# Avoid SIGPIPE on short prompts by feeding licenses from a real file instead of `yes | ...`.
answers="$(mktemp -t android-sdk-licenses-XXXXXX)"
trap 'rm -f "$answers"' EXIT
printf 'y\n%.0s' {1..100} > "$answers"
for package in 'platform-tools' 'platforms;android-34' 'build-tools;34.0.0'; do
  "$TOOLS" --sdk_root="$SDK" --install "$package" < "$answers"
done
"$TOOLS" --sdk_root="$SDK" --licenses < "$answers"
for path in 'platforms/android-34/android.jar' 'build-tools/34.0.0/aapt2'; do
  if [[ ! -f "$SDK/$path" ]]; then
    echo "Android SDK installation incomplete: $SDK/$path" >&2
    exit 1
  fi
done
echo "Android SDK ready at: $SDK"
