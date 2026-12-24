#!/usr/bin/env bash
# Runs on an Android emulator in GitHub Actions. $1 = folder with the two APKs, $2 = output folder.
set -euo pipefail
apks=$1 out=$2
package=io.github.mehulkumars.wearablefreedom.debug
device=00:11:22:33:44:55
mkdir -p "$out"
trap 'adb logcat -d > "$out/logcat.txt" 2>/dev/null || true' EXIT

adb install -r "$apks/app-debug.apk"
adb install -r "$apks/app-debug-androidTest.apk"

echo "== The calls switch, moved by the shell user as Shizuku would =="
adb shell svc bluetooth enable || true
for _ in $(seq 30); do
    [[ $(adb shell settings get global bluetooth_on | tr -d '\r') == 1 ]] && break
    sleep 1
done
sleep 5
export CALLS_DEBUG=1
expect() {
    local wanted=$1; shift
    local got
    got=$(scripts/calls.sh "$@" | tr -d '\r') || { echo "FAILED: calls.sh $*: $got"; exit 1; }
    echo "calls.sh $* -> $got"
    [[ $got == "$wanted" ]] || { echo "FAILED: wanted '$wanted'"; exit 1; }
}
scripts/calls.sh list
expect "calls on" status "$device"
expect "calls off" off "$device"
expect "calls off" status "$device"
expect "calls on" on "$device"

echo "== Android keeps the switch after Bluetooth restarts =="
expect "calls off" off "$device"
adb shell svc bluetooth disable; sleep 6
adb shell svc bluetooth enable; sleep 12
expect "calls off" status "$device"

echo "== The app opens and the screen works =="
adb shell pm grant "$package" android.permission.BLUETOOTH_CONNECT
adb shell am start -W -n "$package/io.github.mehulkumars.wearablefreedom.ui.MainActivity"
sleep 5
adb exec-out screencap -p > "$out/0-app.png"
adb shell pidof "$package" || { echo "FAILED: the app is not running"; exit 1; }
adb shell am force-stop "$package"

adb shell am instrument -w "$package.test/androidx.test.runner.AndroidJUnitRunner" | tee "$out/tests.txt"
adb pull "/sdcard/Android/data/$package/files/pictures/." "$out" || true
grep -q '^OK (' "$out/tests.txt"
