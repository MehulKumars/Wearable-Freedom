#!/usr/bin/env bash
# The one check: tests, lint, all builds, and the permissions the README lists. GitHub and the push guard run exactly this.
# It needs JDK 17 or newer and the Android SDK.
set -euo pipefail
cd "$(dirname "$0")/.."

# Documentation cannot break anything here. On GitHub, build.yml asks the same script.
if [[ -z "${CI:-}" && "$(bash scripts/changed.sh)" == skip ]]; then
  echo "Only documentation changed since origin/main: nothing to test."
  exit 0
fi

# Mistakes in the workflows and shell scripts, found in seconds and without the Android SDK. Each tool is used if it is
# installed.
if command -v shellcheck >/dev/null; then shellcheck --severity=warning scripts/*.sh scripts/emulator/*.sh .githooks/pre-push; fi
if command -v actionlint >/dev/null; then actionlint; fi

sdk=${ANDROID_HOME:-$(sed -n 's/^sdk\.dir=//p' local.properties 2>/dev/null || true)}
if [[ -z "$sdk" && -z "${CI:-}" ]]; then
  echo "Not checked: there is no Android SDK here (ANDROID_HOME). GitHub checks it on the pull request, so read the result there before merging."
  exit 0
fi

# Maven Central sometimes answers "too many requests". Only that gets another go.
log=$(mktemp)
for pause in 60 180 stop; do
  if ./gradlew testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest assemblePreview 2>&1 | tee "$log"; then break; fi
  if [[ $pause == stop ]] || ! grep -qE 'status code (429|50[0-9])|Read timed out' "$log"; then exit 1; fi
  sleep "$pause"
done

aapt2=$(ls "$sdk"/build-tools/*/aapt2 | sort -V | tail -n 1)
"$aapt2" dump permissions app/build/outputs/apk/preview/app-preview.apk |
  sed -n "s/^uses-permission: name='\(.*\)'.*/\1/p" | sort | diff -u scripts/permissions.txt -
