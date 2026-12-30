# Wearable Freedom

Use your watch, earphones and car on your terms. You choose who gets your calls and what happens when a device connects. No maker's app, no root, no account, no internet access.

[![Dragging a headset in front of a watch, building a rule from When, Only if and Then, and switching to dark mode](docs/pictures/demo.gif)](docs/demo.mp4)

**[Watch the whole demo](docs/demo.mp4)** (55 seconds, with sound). It shows the app's real screens with made-up devices.

| | | |
| --- | --- | --- |
| ![The main screen: calls go to the earphones, the watch is next](docs/pictures/devices.jpg) | ![The list of rules](docs/pictures/rules.jpg) | ![A rule: when the earphones connect, only at night, set the volume and play music](docs/pictures/rule.jpg) |

**Status: early test build.** It passes its tests on Android emulators with a pretend watch and earphones, except that calls on Android 16 [sometimes go wrong](#how-well-it-works). It has not been tried with real ones yet, so please report what happens on yours.

## What it does

**Calls go where you want.** Android gives calls to whichever Bluetooth headset connected last, and most cheap watches look like a headset. So a watch and earphones keep taking calls from each other. Here you drag your devices into order. The first one that is connected gets the calls, and the next one steps in when it is away. A device can also never take calls, while you still see on it who is calling.

**Rules: when this, only if that, then this.**

| When | Only if | Then |
| --- | --- | --- |
| A device connects or disconnects | It is between two times | Set the volume for music, calls or ringing |
| A battery runs low | It is a certain day | Play or pause music |
| It is a certain time | Another device is connected or away | Choose who gets calls |
| A call comes in, is picked up or ends | Music is playing or not | Open an app |
| | The phone is charging or not | Ring or vibrate |
| | | Remind you |
| | | Connect or disconnect a device (needs Shizuku) |

There are ready-made rules to start from, such as *Quieter at night* and *Car first while driving*.

**More**

- History shows what ran, how long it took, and what went wrong
- Your own name, colour and symbol for every device
- A sound to find lost earphones or a watch
- A quick settings tile that shows who gets calls, and gives them to the next device when you tap it
- Light, dark, or the colours of your wallpaper
- A copy of all your choices in one file

## Install

1. Open the newest successful run under [Actions](../../actions) and download `wearable-freedom-test-build`. GitHub asks you to sign in for this.
2. Unzip it and install the APK. It is about 3 MB and needs Android 12 or newer. It installs over version 0.2 and keeps your choices.

## Set it up

1. Allow nearby devices, so the app can list yours.
2. Tap **Link** for your watch. In Android's prompt, scroll down and tap **Allow**. The app then puts your earphones before the watch, and you can drag them into another order.
3. If your phone stops apps to save battery, as many from Xiaomi, OnePlus, Oppo and Vivo do, open a device in the app and turn on **Always notice it**.

Android's prompt mentions notifications, SMS, contacts and more, because it is the same for every watch app. An app only gets the ones it asks for in its own code, and this one asks for none of those except notifications.

### Without a watch

All rules work without a watch, except those about calls. Choosing who gets calls needs the watch link or Android's **Phone calls** switch for each device. Only Android's own settings may move that switch, so tap **I have no watch** and choose one of these:

- [Shizuku](https://shizuku.rikka.app/), a free app that lends this one the right to move it, on Android 13 and newer
- a computer, once: `scripts/calls.sh list`, then `scripts/calls.sh off AA:BB:CC:DD:EE:FF`, on Android 13 and newer
- by hand; the app says which switch to move and opens Bluetooth settings

## How a rule stays true

- **Android wakes the app.** Nothing runs all day. Android starts the app when a device comes or goes. For a device with **Always notice it**, it does so even on phones that stop other apps.
- **The app checks for itself.** A signal only makes it look at what is really connected. A signal that comes twice runs a rule once, and one that never came shows up in History.
- **Rules about calls are never stored as done.** The app works out who is first at the moment a call comes, from what is true then. So such a rule holds for exactly as long as its device is there.
- **If two rules disagree,** the app says so, and the one lower in the list wins.

## What it cannot do

- Connect a headset by itself. Android keeps that for its own settings, so without Shizuku the **Connect** button opens Android's list.
- Start a rule about the time to the minute. On a sleeping phone, Android may be a few minutes late.
- See calls without a linked watch.

## What it asks for

| Permission | Why | Does Android ask you? |
| --- | --- | --- |
| Nearby devices | To list paired devices | Yes |
| Manage ongoing calls, through the watch link | To choose which device carries a call | Yes, when you link |
| Notifications | For reminders that you put in a rule, and one when Shizuku has stopped | Yes, when you need it |
| Notice linked devices, work in the background, start after a restart | So that rules run while the app is closed | No |

There is no internet, location, contacts, SMS, phone or overlay permission. Every build fails if [the list](scripts/permissions.txt) changes. The history stays on the phone and never holds who called.

## Before you uninstall

In Settings, tap **Put everything back**. It removes the links and turns on any calls switch the app turned off. Android remembers those switches even after the app is gone.

## How well it works

All of this was measured on Android emulators, not on real phones.

With a pretend watch and earphones, both connected, the watch last:

| Android 14 and 15 | Without the app | With the app |
| --- | --- | --- |
| Answered on the phone or on the watch | Watch, 16 of 16 calls | Earphones, 50 of 50 |
| Earphones leave during a call and come back | Not measured | Watch, then earphones, 25 of 25 |
| Watch set to never, no earphones | Not measured | Phone, 5 of 5 |

The sound is on the watch for about a second before it moves to the earphones. `scripts/emulator/two-headsets.sh` runs this test.

**Android 16 is not reliable yet.** On its emulator, Android itself passes a new call back and forth between two headsets, and sometimes nobody gets it. That went wrong in 4 of 26 calls without the app, and in 12 of 67 with it. When nobody hears a call, the app asks again and in the end sends it to the phone. Whether real phones with Android 16 do this is not known. If yours does, please open an issue.

| Checked on every version | 12 | 12L | 13 | 14 | 15 | 16 | 17 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Rules run in the background when a call comes and ends | Yes | Yes | Yes | Yes | Yes | Yes | Yes |
| Android wakes the app for a linked device after it was stopped | Not tested | Not tested | Not tested | Yes | Yes | Yes | Yes |
| The calls switch moves, for phones without a watch | Not possible | Not possible | Yes | Yes | Yes | Yes | Yes |
| The app moves it through Shizuku | Not possible | Not possible | Yes | Yes | Yes | Yes | Not tested |

## What is next

- Real watches, earphones and phones. Please open an issue with your model and what happened.
- WhatsApp and other internet calls; the app already asks Android for them, but this is untested
- Guided move from the watch maker's app to [Gadgetbridge](https://gadgetbridge.org), an open source app that already works with many watches
- Keeping a watch's time right without an app that is always connected
- Hindi and other languages

## Build it yourself

```bash
./gradlew testDebugUnitTest assemblePreview
```

You need JDK 17 or newer and the Android SDK. Before a pull request, run `bash scripts/check.sh`: it is what GitHub runs, and it runs before every push once you have done `git config core.hooksPath .githooks`. The emulator tests run on GitHub every night when something changed.

Test builds are signed with the public key in `app/debug.keystore`, so only install them from a place you trust. The tests also draw every screen into `app/build/pictures`. Everything the demo video is made of is on the [`demo-video`](../../tree/demo-video/demo) branch.

| Folder | What is in it |
| --- | --- |
| `rules` | Who gets calls, what a rule is and when it runs; plain Kotlin with unit tests |
| `auto` | Wakes up, notices what changed, and does what a rule says |
| `calls` | The links with devices, and moving the sound of a call |
| `switcher` | The calls switch and connecting, through Shizuku or a computer |
| `store` | Your choices and the history |
| `devices`, `ui` | The list of paired devices and the screens |

## Licence

[AGPL-3.0](LICENSE). The typeface is [Anek](https://github.com/EkType/Anek) by Ek Type, under the [Open Font License](licenses/Anek-OFL.txt).
