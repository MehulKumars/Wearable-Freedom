#!/usr/bin/env bash
# Reads or moves the calls switch of a paired Bluetooth device from a computer, without Shizuku.
# Needs adb, USB debugging on the phone, and the app installed. Android remembers the switch,
# so this has to be done only once per device.
#
#   scripts/calls.sh list
#   scripts/calls.sh off AA:BB:CC:DD:EE:FF
#   scripts/calls.sh on AA:BB:CC:DD:EE:FF
set -euo pipefail

name=io.github.mehulkumars.wearablefreedom
main=$name.switcher.CallsSwitchCli

if [[ ! ${1:-} =~ ^(list|status|on|off)$ ]] ||
    { [[ $1 != list ]] && [[ ! ${2:-} =~ ^([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}$ ]]; }; then
    sed -n '2,8s/^# \{0,1\}//p' "$0" >&2
    exit 2
fi

for package in "$name" "$name.debug"; do
    apk=$(adb shell pm path "$package" 2>/dev/null | tr -d '\r' | sed -n 's/^package://p' | head -n 1) || true
    [[ -n $apk ]] && break
done
if [[ -z $apk ]]; then
    echo "Install Wearable Freedom on the phone first." >&2
    exit 1
fi

adb shell "CALLS_DEBUG=${CALLS_DEBUG:-} CLASSPATH=$apk app_process / $main $1 ${2:-}"
