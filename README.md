# Wearable Freedom

Use your watch and earphones on your terms: you choose which Bluetooth device gets phone calls.

**Status: early test build.** Moving the calls switch is tested on Android 13 to 16 emulators, both through Shizuku and from a computer. It has not been tried with real watches and earphones yet.

## The problem

Android gives calls to whichever Bluetooth headset connected last, and a watch that can take calls counts as a headset. Wear a watch and earphones together and they keep taking calls from each other.

Android has a switch that solves this, called **Phone calls**, on each device's page in Bluetooth settings. It is hard to find, and it only does on or off. This app moves it for you.

## What you can choose

| Choice | What happens |
| --- | --- |
| Takes calls | Calls can always go to this device |
| Takes calls when it is alone | Gives calls up while a "Takes calls" device is connected, and takes them back about 10 seconds after it leaves |
| Never takes calls | Stays connected for everything else |
| Leave as it is | Android decides, as it does without the app |

For earphones and a watch, set the earphones to "Takes calls" and the watch to "Takes calls when it is alone" or "Never takes calls".

If you use the watch maker's own app, a watch that never takes calls may also stop showing who is calling.

## Install

1. Open the newest successful run under [Actions](../../actions) and download `wearable-freedom-test-build`. GitHub asks you to sign in for this.
2. Unzip it and install the APK. The phone needs Android 12 or newer, and Android 13 or newer for automatic switching.

## Let the app move the switch

Android keeps the switch for its own settings. There are three ways around that. On Android 12, only the last one works.

- **Shizuku**, for automatic switching. [Shizuku](https://shizuku.rikka.app/) is a free app that lends other apps the rights of a connected computer, without rooting the phone. It usually has to be started again after the phone restarts.
- **A computer, once.** This is enough for "Never takes calls", because Android remembers the switch:

  ```bash
  scripts/calls.sh list
  scripts/calls.sh off AA:BB:CC:DD:EE:FF
  ```

- **By hand.** The app tells you which switch to move and opens Bluetooth settings.

On Xiaomi, Redmi and POCO phones, also turn on **Autostart** for the app, or it may not notice when a device connects.

## Before you uninstall

Tap **Put everything back**. Android remembers the switch even after the app is gone.

## What it asks for

| Permission | Why |
| --- | --- |
| Nearby devices | To list paired devices and notice when one connects |
| Notifications | For one reminder when automatic switching stops working |
| Shizuku | To move the calls switch |

There is no internet, location, contacts, phone or overlay permission. Every build fails if the list grows. Nothing runs in the background either: Android wakes the app when a Bluetooth device connects or leaves.

## What is next

- Guided move from the watch maker's app to [Gadgetbridge](https://gadgetbridge.org), an open source app that already works with many watches
- Keeping a watch's time right without an app that is always connected

## Build it yourself

```bash
./gradlew assembleDebug
```

You need JDK 17 or newer and the Android SDK. Test builds are signed with the public key in `app/debug.keystore`, so only install them from a place you trust.

| Folder | What is in it |
| --- | --- |
| `rules` | Decides where each switch belongs; plain Kotlin with unit tests |
| `switcher` | Reads and moves the switch, through Shizuku or a computer |
| `auto` | Reacts when devices connect or leave |
| `devices`, `ui` | The list of paired devices and the screen |

## Licence

[AGPL-3.0](LICENSE)
