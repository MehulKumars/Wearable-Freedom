#!/usr/bin/env bash
# Runs on an Android emulator in GitHub Actions. $1 = folder with the two APKs, $2 = output folder.
set -euo pipefail
apks=$1 out=$2
package=io.github.mehulkumars.wearablefreedom.debug
device=00:11:22:33:44:55
mkdir -p "$out"
touch "$out/started" # The workflow starts the emulator again when this is missing.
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

activity=$package/io.github.mehulkumars.wearablefreedom.ui.MainActivity
runner=$package.test/androidx.test.runner.AndroidJUnitRunner
tests=io.github.mehulkumars.wearablefreedom
log() { adb logcat -d -s CallRouter:D AudioHardening AwakeService WearableFreedom ActivityManager:W AndroidRuntime:E; }
give_up() { echo "FAILED: $1"; log | tail -n 80; exit 1; }
wait_for() {  # seconds, then a command that has to succeed
    local i
    for (( i = 0; i < $1; i++ )); do "${@:2}" > /dev/null 2>&1 && return 0; sleep 1; done
    return 1
}
running() { [[ -n $(adb shell pidof "$package" | tr -d '\r') ]]; }
music() { adb shell cmd media_session volume --stream 3 --get | tr -d '\r' | sed -n 's/.*volume is \([0-9]*\) in range \[\([0-9]*\)\.\.\([0-9]*\)\].*/\1 \3/p'; }
music_is() { local now max; read -r now max <<< "$(music)"; [[ $now == $(( (max * $1 + 50) / 100 )) ]]; }
set_music() { adb shell cmd media_session volume --stream 3 --set "$1" > /dev/null; }
history() { adb shell run-as "$package" cat files/history.json; }

# Puts choices into the app as its own file, so that no test depends on where a button is.
choose() {
    adb shell am force-stop "$package"
    printf '{"app":"wearable-freedom","version":1,"devices":[{"address":"%s","name":"","seenAs":"Pretend","colour":0,"kind":"WATCH","calls":"NEVER"}],"rules":[%s],"shade":"SYSTEM"}' \
        "$device" "$1" > "$out/setup.json"
    adb push "$out/setup.json" /data/local/tmp/setup.json > /dev/null
    adb shell "run-as $package sh -c 'mkdir -p files; cp /data/local/tmp/setup.json files/setup.json'"
}
open_app() { adb shell am start -W -n "$activity" > /dev/null; sleep "${1:-3}"; }
go_home() { adb shell input keyevent KEYCODE_HOME; sleep 1; }

echo "== The app opens =="
adb shell pm grant "$package" android.permission.BLUETOOTH_CONNECT
open_app 5
adb exec-out screencap -p > "$out/0-app.png"
running || give_up "the app is not running"

echo "== Android tells the app about a call once the watch is linked, and a rule runs in the background =="
link_watch() { adb shell cmd role add-role-holder --user 0 android.app.role.COMPANION_DEVICE_WATCH "$package"; }
# A freshly started emulator is sometimes too busy to answer.
link_watch || { sleep 20; link_watch; } || { sleep 30; link_watch; }
# Android 17 can apply its limits on sound in the background to every app, as it will for new ones.
if (( api >= 37 )); then adb shell cmd audio set-enable-hardening enable; fi
choose '{"id":"ring","name":"Ring","on":true,"when":{"kind":"callRings"},"onlyIf":[],"then":[{"kind":"setVolume","sound":"MUSIC","percent":80}]},
        {"id":"end","name":"End","on":true,"when":{"kind":"callEnds"},"onlyIf":[],"then":[{"kind":"setVolume","sound":"MUSIC","percent":20}]}'
call_runs_rules() {
    open_app; go_home
    set_music 5
    adb logcat -c
    adb emu gsm call 5550100 > /dev/null
    wait_for 20 music_is 80 || give_up "the rule for a ringing call left the volume at $(music)"
    adb emu gsm cancel 5550100 > /dev/null
    wait_for 20 music_is 20 || give_up "the rule for the end of a call left the volume at $(music)"
}
call_runs_rules
log | grep -q 'sound=' || give_up "the app did not hear about the call"
history | tee "$out/history.json"; echo
history | grep -q 'Done in' || give_up "the history does not say so"

if (( api >= 34 )); then
    echo "== Android wakes the app for a linked device, even when the app is not running =="
    adb shell cmd companiondevice associate 0 "$package" "$device"
    open_app; go_home
    adb shell am kill "$package"
    wait_for 15 eval '! running' || adb shell am crash "$package" || true
    sleep 2
    running && echo "Android keeps the app running, so this proves nothing"
    links=$(adb shell cmd companiondevice list 0 | tr -d '\r')
    # The list looks different in every version. Newer ones begin with the highest number given out.
    link=$(sed -n 's/^Max ID: *//p' <<< "$links")
    [[ -n $link ]] || link=$(grep -i "$device" <<< "$links" | grep -oE '[0-9]+$' | tail -n 1)
    echo "$links"
    if [[ -n $link ]]; then
        adb shell cmd companiondevice simulate-device-appeared "$link" || adb shell cmd companiondevice simulate-device-event "$link" 2 || true
        wait_for 15 running || give_up "the app did not wake up"
        echo "awake: process $(adb shell pidof "$package")"
        adb shell cmd companiondevice simulate-device-disappeared "$link" || true
    else
        echo "FAILED: no link to try"; exit 1
    fi
fi

echo "== The small build that people install behaves the same =="
adb install -r "$apks/app-preview.apk"
call_runs_rules
if (( api >= 33 )); then
    scripts/calls.sh list
    expect "calls off" off "$device"
    expect "calls on" on "$device"
fi
for _ in 1 2 3; do
    adb shell am force-stop "$package"
    adb shell am start -W -n "$activity" | tr -d '\r' | grep TotalTime
done
adb exec-out screencap -p > "$out/1-small.png"
adb install -r "$apks/app-debug.apk"
choose ''

# Shizuku 13.6 does not notice a permission granted from outside on Android 17, where only its own
# prompt works. The switch itself was moved above, in the same way.
if (( api >= 33 && api < 37 )); then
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
