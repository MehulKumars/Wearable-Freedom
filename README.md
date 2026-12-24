# Wearable Freedom

Use your watch and earphones on your terms: you choose which Bluetooth device gets your calls. No Shizuku, no root, no computer.

**Status: early test build.** It passes a test with a pretend watch and earphones on an Android emulator. It has not been tried with real ones yet, so please report what happens on yours.

## The problem

Android gives calls to whichever Bluetooth headset connected last, and most cheap watches that take calls look like a headset. Wear a watch and earphones together and they keep taking calls from each other.

## What you can choose

| Choice | What happens |
| --- | --- |
| Takes calls | Calls go to this device whenever it is connected |
| Takes calls when it is alone | Gives calls up while a "Takes calls" device is connected |
| Never takes calls | You can still see who is calling and answer on it, but the sound goes to another device or the phone |
| Leave as it is | Android decides, as it does without the app |

For earphones and a watch, set the earphones to "Takes calls" and the watch to "Takes calls when it is alone". You can then answer on the watch and talk through the earphones. If you switch the sound yourself during a call, the app leaves it there.

## Install

1. Open the newest successful run under [Actions](../../actions) and download `wearable-freedom-test-build`. GitHub asks you to sign in for this.
2. Unzip it and install the APK. The phone needs Android 12 or newer.

## Set it up

1. Allow Nearby devices, so the app can list your watch and earphones.
2. Tap **Link** next to your watch. In Android's prompt, scroll down and tap **Allow**.
3. Choose a rule for each device.

Android's prompt mentions notifications, SMS, contacts and more, because it is the same for every watch app. An app only gets the ones it asks for in its own code, and this one asks for none of those except notifications.

### Without a watch

The link needs a watch. For two headsets, or earphones and a car, tap **I have no watch**. The app then uses the **Phone calls** switch that Android has for each device. Only Android's settings may move that switch, so choose one of these:

- [Shizuku](https://shizuku.rikka.app/), a free app that lends this one the right to move it, on Android 13 and newer
- a computer, once: `scripts/calls.sh list`, then `scripts/calls.sh off AA:BB:CC:DD:EE:FF`, on Android 13 and newer
- by hand; the app says which switch to move and opens Bluetooth settings

## Before you uninstall

Tap **Put everything back**. It removes the link and turns on any calls switch the app turned off. Android remembers those switches even after the app is gone.

## What it asks for

| Permission | Why |
| --- | --- |
| Nearby devices | To list paired devices |
| Manage ongoing calls, through the watch link | To choose which device carries a call |
| Notifications | For one reminder, only when you use Shizuku and it stops |

There is no internet, location, contacts, SMS or overlay permission. Every build fails if the list grows. Nothing keeps running in the background. Android starts the app when a call begins or, without a watch link, when a device connects.

## How well it works

On an Android 14 emulator with a pretend watch and earphones, both connected, with the watch last:

| | Without the app | With the app |
| --- | --- | --- |
| Answered on the phone | Watch | Earphones |
| Answered on the watch | Not measured | Earphones |
| Earphones come back during a call | Not measured | Earphones |
| Watch set to never, no earphones | Not measured | Phone |

The sound is on the watch for 0.15 to 0.5 seconds before it moves. `scripts/emulator/two-headsets.sh` runs this test.

## What is next

- WhatsApp and other internet calls; the app already asks Android for them, but this is untested
- Volume for each device
- Guided move from the watch maker's app to [Gadgetbridge](https://gadgetbridge.org), an open source app that already works with many watches
- Keeping a watch's time right without an app that is always connected

## Build it yourself

```bash
./gradlew assembleDebug
```

You need JDK 17 or newer and the Android SDK. Test builds are signed with the public key in `app/debug.keystore`, so only install them from a place you trust.

| Folder | What is in it |
| --- | --- |
| `rules` | Decides where a call belongs; plain Kotlin with unit tests |
| `calls` | The watch link, and moving the sound of a call |
| `switcher` | The calls switch, through Shizuku or a computer |
| `auto` | Reacts when devices connect or leave |
| `devices`, `ui` | The list of paired devices and the screen |

## Licence

[AGPL-3.0](LICENSE)
