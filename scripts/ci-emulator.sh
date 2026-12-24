#!/usr/bin/env bash
# Runs on an Android emulator in GitHub Actions. $1 = folder with the two APKs, $2 = output folder.
set -euo pipefail
apks=$1 out=$2
package=io.github.mehulkumars.wearablefreedom.debug
device=00:11:22:33:44:55
mkdir -p "$out"
api=$(adb shell getprop ro.build.version.sdk | tr -d '\r')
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
# The device is not paired, because an emulator has nothing to pair with. Android forgets the
# switch of an unpaired device when Bluetooth stops, so remembering cannot be tested here.
if (( api >= 33 )); then
    scripts/calls.sh list
    expect "calls on" status "$device"
    expect "calls off" off "$device"
    expect "calls off" status "$device"
    expect "calls on" on "$device"
else
    ! scripts/calls.sh status "$device" 2>&1 | tee "$out/refused.txt"
    grep -q "by hand" "$out/refused.txt"
fi

echo "== The app opens and the screen works =="
adb shell pm grant "$package" android.permission.BLUETOOTH_CONNECT
adb shell am start -W -n "$package/io.github.mehulkumars.wearablefreedom.ui.MainActivity"
sleep 5
adb exec-out screencap -p > "$out/0-app.png"
adb shell pidof "$package" || { echo "FAILED: the app is not running"; exit 1; }
adb shell am force-stop "$package"

runner=$package.test/androidx.test.runner.AndroidJUnitRunner
tests=io.github.mehulkumars.wearablefreedom
adb shell am instrument -w -e class "$tests.MainScreenTest" "$runner" | tee "$out/tests.txt"
adb pull "/sdcard/Android/data/$package/files/pictures/." "$out" || true
grep -q '^OK (' "$out/tests.txt"

echo "== Android tells the app about a call once the watch is linked =="
adb shell cmd role add-role-holder --user 0 android.app.role.COMPANION_DEVICE_WATCH "$package"
echo '<?xml version="1.0" encoding="utf-8"?><map><string name="00:11:22:33:44:55">NEVER</string></map>' > "$out/rules.xml"
adb push "$out/rules.xml" /data/local/tmp/rules.xml > /dev/null
adb shell "run-as $package sh -c 'mkdir -p shared_prefs; cp /data/local/tmp/rules.xml shared_prefs/rules.xml'"
adb shell am start -W -n "$package/io.github.mehulkumars.wearablefreedom.ui.MainActivity" > /dev/null
sleep 3
adb logcat -c
adb emu gsm call 5550100
for _ in $(seq 20); do
    adb logcat -d -s CallRouter:D | grep -q 'sound=' && break
    sleep 1
done
adb emu gsm cancel 5550100
adb logcat -d -s CallRouter:D | tail -n 3
adb logcat -d -s CallRouter:D | grep -q 'sound=' || { echo "FAILED: the app did not hear about the call"; exit 1; }

if (( api >= 33 )); then
    echo "== The app moves the switch through Shizuku =="
    adb install -r "$apks"/shizuku*.apk
    adb shell pm grant "$package" moe.shizuku.manager.permission.API_V23
    library=$(adb shell pm path moe.shizuku.privileged.api | tr -d '\r' | sed -n 's/^package:\(.*\)\/base.apk$/\1/p')/lib/x86_64/libshizuku.so
    adb shell "$library" | tail -n 5
    sleep 3
    adb shell am instrument -w -e class "$tests.ShizukuTest" "$runner" | tee "$out/shizuku.txt"
    if ! grep -q '^OK (' "$out/shizuku.txt"; then
        adb logcat -d | grep -iE 'shizuku|wearablefreedom|CallsSwitch|app_process|AndroidRuntime' | tail -n 150
        exit 1
    fi
fi
