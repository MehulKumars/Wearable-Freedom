#!/usr/bin/env bash
# A watch and earphones on an Android emulator, and a phone call. Shows who gets the sound without
# the app, and with it. $1 = folder with the two APKs, $2 = output folder, ROUNDS = how often the
# checks with the app are repeated, BASELINE = how many calls to measure without the app first.
# REPORT_ONLY=yes tells about wrong calls without failing.
set -uo pipefail
apks=$1 out=$2
here=$(cd "$(dirname "$0")" && pwd)
name=io.github.mehulkumars.wearablefreedom
package=$name.debug
number=5550100
mkdir -p "$out"
failures=0

say() { echo; echo "== $*"; }
fail() {
    echo "FAILED: $*"; failures=$((failures + 1))
    echo "-- what the app and Android did"
    adb logcat -d -v time -s CallRouter Telecom | grep -E 'CallRouter|AudioRoute|BluetoothRoute|BluetoothState|BluetoothDevice' | tail -n 90 | cut -c1-260
    for d in watch earphones; do echo "-- $d"; tail -n 6 "$out/$d.log"; done
}
picture() { adb exec-out screencap -p > "$out/$1.png"; }

helper() {
    local paths
    paths=$(for p in "$package" "$package.test"; do adb shell pm path "$p" | tr -d '\r' | sed 's/^package://'; done | paste -sd:)
    adb shell "CLASSPATH=$paths app_process / $name.PairingHelper $*" | tr -d '\r'
}
sound() { grep -o 'sound o[nf]*' "$out/$1.log" | tail -n 1 | cut -d' ' -f2; }
who() { for d in watch earphones; do [[ $(sound $d) == on ]] && echo -n "$d "; done; echo; }
# Waits until the sound is where it should be and stays there for two seconds.
expect() {
    local start=$SECONDS steady=0 got
    while (( SECONDS - start < 14 && steady < 4 )); do
        got=$(who | xargs)
        [[ $got == "$1" ]] && steady=$((steady + 1)) || steady=0
        sleep 0.5
    done
    echo "sound is on: ${got:-the phone}   (wanted: ${1:-the phone}, right after about $((SECONDS - start - 2)) seconds)"
    (( steady >= 4 )) || fail "$2"
}
ring() { adb logcat -d >> "$out/logcat.txt"; adb logcat -c; adb emu gsm call $number > /dev/null; sleep 4; }
# grep reads to the end: leaving early would break the pipe, and pipefail would call that "not found".
answered() { adb shell dumpsys telephony.registry | grep 'mCallState=2' > /dev/null; }
# Rings and answers, on the phone or on the watch. The simulator sometimes drops a call before it is
# answered, which says nothing about the app, so then it rings again.
answer_on() {
    for _ in 1 2 3 4; do
        ring
        if [[ $1 == watch ]]; then
            kill -USR1 $watch_process
        else
            date +'%s.%3N answering on the phone' >> "$out/watch.log"
            adb shell input keyevent KEYCODE_CALL
        fi
        sleep 2; answered && return
        echo "the simulator dropped the call"
        hang_up
    done
    fail "no call could be answered on the $1"
}
hang_up() { adb emu gsm cancel $number > /dev/null; sleep 4; }
tap() {
    adb shell uiautomator dump /sdcard/screen.xml > /dev/null 2>&1
    adb shell cat /sdcard/screen.xml > "$out/screen.xml"
    local spot
    spot=$(python3 - "$out/screen.xml" "$1" <<'PY'
import re, sys, xml.etree.ElementTree as tree
for node in tree.parse(sys.argv[1]).iter('node'):
    if re.fullmatch(sys.argv[2], node.get('text', '')):
        a, b, c, d = map(int, re.findall(r'\d+', node.get('bounds')))
        print((a + c) // 2, (b + d) // 2)
        break
PY
    )
    [[ -n $spot ]] || { echo "no \"$1\" on the screen"; return 1; }
    # shellcheck disable=SC2086
    adb shell input tap $spot
}

say "Two pretend headsets"
adb install -r "$apks/app-debug.apk" > /dev/null
adb install -r "$apks/app-debug-androidTest.apk" > /dev/null
adb shell settings put global hide_error_dialogs 1
adb shell svc bluetooth disable; sleep 3
python3 "$here/headset.py" "Pretend Watch" android-netsim:name=watch "$out/watch.log" > "$out/watch.txt" 2>&1 &
watch_process=$!
python3 "$here/headset.py" "Pretend Earphones" android-netsim:name=earphones "$out/earphones.log" > "$out/earphones.txt" 2>&1 &
sleep 4
watch=$(awk '$2 == "ready" {print $3}' "$out/watch.log")
earphones=$(awk '$2 == "ready" {print $3}' "$out/earphones.log")
echo "watch $watch, earphones $earphones"
adb shell svc bluetooth enable; sleep 5
restart_bluetooth() {
    adb shell svc bluetooth disable > /dev/null; sleep 5
    adb shell svc bluetooth enable > /dev/null; sleep 5
}
# Android stays busy with a freshly paired device, and then neither pairs nor connects the next one.
# A restart of Bluetooth clears that.
echo "pair watch: $(helper pair "$watch")"; restart_bluetooth
echo "pair earphones: $(helper pair "$earphones")"; restart_bluetooth

# Connects both, the watch last. The watch has to be the last one, so both are taken off first.
connect_both() {
    local d
    for d in watch earphones; do
        [[ $(helper connect "${!d}" 30) == ok ]] || { echo "$d did not connect"; return 1; }
    done
    for d in watch earphones; do helper disconnect "${!d}" > /dev/null; done
    for d in earphones watch; do
        [[ $(helper connect "${!d}" 30) == ok ]] || { echo "$d did not connect again"; return 1; }
    done
    sleep 2
}

# The simulator sometimes breaks by itself. So first make sure that it does what a real phone does
# without the app: the watch, which connected last, gets the call and keeps it.
healthy=no
for try in 1 2 3 4; do
    say "Without the app: the watch connected last (try $try)"
    if connect_both; then
        answer_on phone; sleep 6; who_without=$(who | xargs)
        echo "sound is on: ${who_without:-the phone}"
        hang_up
        [[ $who_without == watch ]] && { healthy=yes; break; }
    fi
    echo "-- the simulator is not ready"
    adb logcat -d -v time | grep -E 'HeadsetService|HeadsetStateMachine|HeadsetClient|bta_ag|BTA_AG|bond|btm_sec' | tail -n 25 | cut -c1-220
    restart_bluetooth
done
if [[ $healthy == no ]]; then
    # This says nothing about the app, so it is no failure. It is no success either, so say it out loud.
    echo "::warning title=Not tested::The Bluetooth simulator did not work, so calls with two devices were not tested on this Android version"
    echo "Calls with two devices: **not tested**, because the Bluetooth simulator did not work." >> "${GITHUB_STEP_SUMMARY:-/dev/null}"
    # shellcheck disable=SC2046 # one process number each
    kill $(jobs -p) 2> /dev/null
    exit 0
fi

for n in $(seq "${BASELINE:-0}"); do
    say "Without the app, measured ($n)"
    if (( n % 2 )); then answer_on phone; else answer_on watch; fi
    sleep 6; got=$(who | xargs); echo "MEASURED: ${got:-nobody}"
    hang_up
done

failures=0 # From here on it is about the app.
say "Link the watch, by tapping through Android's own prompt"
adb shell pm grant "$package" android.permission.BLUETOOTH_CONNECT
adb shell am start -W -n "$package/$name.ui.MainActivity" > /dev/null; sleep 8
tap "Wait" > /dev/null && sleep 5  # a slow emulator complains about its own home screen
picture 1-app
tap "Link Pretend Watch"; sleep 6
picture 2-prompt
# Newer Android versions only enable the button after the list has been scrolled to its end.
for _ in 1 2 3; do adb shell input swipe 540 1500 540 1050 150; sleep 1; done
tap "Allow|ALLOW" || true; sleep 4
picture 3-linked
if ! adb shell cmd appops get "$package" MANAGE_ONGOING_CALLS | grep allow > /dev/null; then
    fail "linking through the prompt"
    adb shell cmd companiondevice associate 0 "$package" "$watch" android.app.role.COMPANION_DEVICE_WATCH; sleep 3
    adb shell cmd role add-role-holder --user 0 android.app.role.COMPANION_DEVICE_WATCH "$package"; sleep 2
fi
echo "right to manage calls: $(adb shell cmd appops get "$package" MANAGE_ONGOING_CALLS | tr -d '\r' | tr '\n' ' ')"
echo "permissions granted:"
adb shell dumpsys package "$package" | tr -d '\r' | grep -E 'android\.permission\.[A-Z_]+: granted=true' | sort -u
adb shell input keyevent KEYCODE_HOME

rule() {
    adb shell am force-stop "$package"
    printf '{"app":"wearable-freedom","version":1,"devices":[{"address":"%s","name":"","seenAs":"Pretend Earphones","colour":0,"kind":"EARPHONES","calls":"IN_LINE"},{"address":"%s","name":"","seenAs":"Pretend Watch","colour":1,"kind":"WATCH","calls":"%s"}],"rules":[%s],"shade":"SYSTEM"}' \
        $earphones $watch "$1" "${2:-}" > "$out/setup.json"
    adb push "$out/setup.json" /data/local/tmp/setup.json > /dev/null
    adb shell "run-as $package sh -c 'mkdir -p files; cp /data/local/tmp/setup.json files/setup.json'"
    adb shell am start -W -n "$package/$name.ui.MainActivity" > /dev/null; sleep 2
    adb shell input keyevent KEYCODE_HOME; sleep 1
}
rule IN_LINE

for round in $(seq "${ROUNDS:-1}"); do
    say "With the app: answered on the phone ($round)"
    answer_on phone; expect earphones "answering on the phone"
    hang_up

    say "With the app: answered on the watch ($round)"
    answer_on watch; expect earphones "answering on the watch"
    hang_up

    say "With the app: earphones leave during a call, then come back ($round)"
    answer_on phone
    echo "disconnect: $(helper disconnect $earphones)"; expect watch "the watch steps in"
    echo "connect: $(helper connect $earphones)"; expect earphones "earphones that come back get the call"
    hang_up
    # The watch goes back to being the last one that connected.
    helper disconnect $watch > /dev/null; helper connect $watch > /dev/null; sleep 2
done

say "With the app: a watch that never takes calls, and no earphones"
rule NEVER
echo "disconnect: $(helper disconnect $earphones)"
answer_on phone; expect "" "the phone keeps the call"
hang_up

say "With the app: a rule for the moment the earphones connect, while the app is in the background"
rule IN_LINE "{\"id\":\"a\",\"name\":\"Louder\",\"on\":true,\"when\":{\"kind\":\"connects\",\"device\":\"$earphones\"},\"onlyIf\":[],\"then\":[{\"kind\":\"setVolume\",\"sound\":\"RING\",\"percent\":100}]}"
adb shell cmd media_session volume --stream 2 --set 2 > /dev/null
echo "connect: $(helper connect $earphones)"; sleep 5
adb shell cmd media_session volume --stream 2 --get | grep volume
adb shell "run-as $package cat files/history.json" | tee "$out/history.json"; echo
grep -q 'Done in' "$out/history.json" || fail "the rule for the earphones did not run"
picture 4-after-rule

say "Logs"
for d in watch earphones; do echo "-- $d"; cat "$out/$d.log"; tail -n 5 "$out/$d.txt"; done
adb logcat -d >> "$out/logcat.txt"
grep -a ' CallRouter: ' "$out/logcat.txt" | cut -c1-200 | tail -n 120
# shellcheck disable=SC2046 # one process number each
kill $(jobs -p) 2> /dev/null

echo; echo "failures with the app: $failures"
echo "Calls with two devices: tested, $failures failures." >> "${GITHUB_STEP_SUMMARY:-/dev/null}"
(( failures == 0 )) && exit 0
[[ ${REPORT_ONLY:-} == yes ]] || exit 1
# Android 16 on the emulator loses some of these calls without the app too, see README.md.
echo "::warning title=Calls on this Android version::$failures checks went wrong. Android's own Bluetooth is unreliable here, so this does not fail the build."
