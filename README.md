<p align="center">
  <img src="docs/banner.png" alt="Display Tweaks: screen settings Android hides, limits or never had" width="100%">
</p>

<p align="center">
  <a href="https://github.com/Bluscream/display-tweaks/releases/latest"><img alt="Latest release" src="https://img.shields.io/github/v/release/Bluscream/display-tweaks?logo=android&color=FFB95C"></a>
  <a href="https://github.com/Bluscream/display-tweaks/releases"><img alt="Downloads" src="https://img.shields.io/github/downloads/Bluscream/display-tweaks/total?color=FFB95C"></a>
  <img alt="Android 12+" src="https://img.shields.io/badge/Android-12%2B-3DDC84?logo=android&logoColor=white">
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white">
  <img alt="Shizuku or root" src="https://img.shields.io/badge/works%20with-Shizuku%20or%20root-4C6EF5">
  <a href="LICENSE"><img alt="Unlicense" src="https://img.shields.io/github/license/Bluscream/display-tweaks"></a>
</p>

An Android app for screen settings that are buried, limited or missing: resolution and density with automatic undo,
darker and brighter than the slider allows, colours, night mode, touch lock, privacy switches and hidden system settings.

<details open>
<summary><b>Screenshots</b></summary>

**Phone**

| ![Light page on a phone](docs/screenshots/phone-light.png) | ![Screen page on a phone](docs/screenshots/phone-screen.png) | ![Privacy page on a phone](docs/screenshots/phone-privacy.png) |
| :---: | :---: | :---: |
| **Light:** brightness beyond both limits | **Screen:** resolution, density and rotation | **Privacy:** quick and strict blocks |
| ![Tweaks page on a phone](docs/screenshots/phone-tweaks.png) | ![Touch Lock page on a phone](docs/screenshots/phone-touch-lock.png) | ![Settings page on a phone](docs/screenshots/phone-settings.png) |
| **Tweaks:** settings Android buries | **Touch Lock:** ignores touches until you unlock | **Settings:** access, automation, panic and restore |

**Tablet**

| ![Light page on a tablet](docs/screenshots/tablet-light.png) | ![Screen page on a tablet](docs/screenshots/tablet-screen.png) |
| :---: | :---: |
| **Light:** brightness, saturation and colours | **Screen:** resolution, density, rotation and picture size |
| ![Privacy page on a tablet](docs/screenshots/tablet-privacy.png) | ![Tweaks page on a tablet](docs/screenshots/tablet-tweaks.png) |
| **Privacy:** quick blocks, and strict ones nothing else can lift | **Tweaks:** settings Android buries or only offers over adb |
| ![Touch Lock page on a tablet](docs/screenshots/tablet-touch-lock.png) | ![Settings page on a tablet](docs/screenshots/tablet-settings.png) |
| **Touch Lock:** ignores touches until you hold a key or the button | **Settings:** access, automation, panic and restore |

</details>

> [!NOTE]
> ## Install
>
> <img align="right" width="150" src="docs/fdroid-qr.png" alt="QR code: add the F-Droid repository">
>
> ### [F-Droid](https://fdroid.link/#https://fdroid.minopia.de/fdroid/repo?fingerprint=6F9F2C2D1C3961C60CDD524F8C23538EE2D1455379D4BD7A6E6CF527E416C949) (recommended)
>
> Scan the code or [open this link](https://fdroid.link/#https://fdroid.minopia.de/fdroid/repo?fingerprint=6F9F2C2D1C3961C60CDD524F8C23538EE2D1455379D4BD7A6E6CF527E416C949) on your device, tap **Add repository**, then install **Display Tweaks**. F-Droid tells you about updates.
>
> ### [Obtainium](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/Bluscream/display-tweaks)
>
> [Add Display Tweaks](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/Bluscream/display-tweaks) to get updates straight from GitHub.
>
> ### [APK](https://github.com/Bluscream/display-tweaks/releases/latest)
>
> Download `display-tweaks-<version>.apk`, open it and allow installing from that source. You have to update it yourself.
>
> <details>
> <summary>Add the F-Droid repository by hand</summary>
>
> In F-Droid, open the repository list, tap **+** and enter `fdroid.minopia.de`. The fingerprint must match:
>
> ```
> 6F9F2C2D1C3961C60CDD524F8C23538EE2D1455379D4BD7A6E6CF527E416C949
> ```
>
> This is the developer's own repository, not the official F-Droid one. It also has Bluscream's other apps.
>
> </details>

After installing, allow [Shizuku](https://shizuku.rikka.app/) or root under **Settings** in the app. Everything else there is optional.

Requires Android 12 (API 31) or newer.

## Features

- **Nothing locks you out:** a change that could make the screen unusable asks *Keep this change?* and is undone
  after 15 seconds without an answer, also if the app crashes, the screen turns off or the device restarts.
- **Resolution and density** of the screen.
- **Brightness** from below the minimum (Extra Dim, dark overlay) to above the maximum (colour boost, white overlay).
- **Saturation** from 0 to 200 %, also without root. Contrast and colour channels with root.
- **Zoom (overscan)** to hide a damaged edge. Not on headsets, where it would move windows out of view.
- **Colour filter** in any colour, without root.
- **Rotation** for every app, including ones that refuse to turn, also by sensor in one direction only, with buttons in the notification shade.
- **Audio:** quieter than the lowest step and louder than 100 %, and muting single apps.
- **Night mode** in one tap: dark theme, night light, Extra Dim, Do Not Disturb, and torch and LEDs kept off.
- **Keep awake** tile for 5, 10 or 30 minutes or without an end, like Caffeine.
- **Touch lock** for videos, cleaning the screen or small children.
- **Privacy:** block all sensors, camera, microphone and location. The strict blocks stay on after a restart.
- **ADB requests** answered for you: accepted on Wi-Fi you trust, rejected everywhere else. Off by default.
- **Hidden settings** such as an endless display timeout, lock delay, back gesture width and what airplane mode turns off.
- **Apps page:** every app with its details, freezing, home screen shortcuts that thaw an app and freeze it again when the
  screen turns off, and settings per app such as sound.
- **Accessibility button** that opens any app, or lets you choose between several, also frozen ones.
- **Shortcuts** and that button can also open what an app offers inside: its own shortcuts, its pages, and what its shortcut wizard makes.
- **Power menu** with recovery, bootloader and restarting the launcher or SystemUI, if you like in place of Android's own.
- **Home Assistant** through your own MQTT broker: the settings appear there as one device.
- **Windows from other devices:** Home Assistant or adb can show a message with buttons and a picture over any app, and hears
  which button you pressed.
- **VR page** on Meta Quest headsets: render resolution, refresh rate, performance levels, boundary, sensor and more.
- **Reset circles** next to every slider.
- **Quick Settings tiles**, a **Tasker / Locale plugin** (tested with Automate) and broadcasts.
- **Panic** and **Restore everything** put your settings back.

### What needs what

| Access | Gives you |
| :-- | :-- |
| **Shizuku** (no root) | Almost everything |
| **Root** (Magisk) | Also contrast, colour channels, colour boost, LED control and picture borders |
| **Dhizuku** (device owner) | The strict privacy blocks |
| **Overlay service** (accessibility) | Overlays, touch lock, panic keys and most saturation levels. It reads nothing from other apps. |
| **ADB requests service** (accessibility) | Automatic answers to adb prompts. Reads only those prompts. |
| **Power menu service** (accessibility) | Opens this app's power menu in place of Android's. Reads only which window opens. |
| **Accessibility button service** (accessibility) | Opens the apps that you put on Android's accessibility button. Sees nothing of other apps. |
| **Firewall guide** (accessibility) | Finds an app in Shizuku-Next's firewall. Reads only Shizuku, and switches itself off. |

It can also see which apps are installed, for the Apps page, and use the network, only for the broker and the hosts you enter. Nothing else
leaves the device. Notifications show a running connection and apps that a shortcut thawed.

### Changes that ask

Resolution, density, borders, zoom, a fixed rotation, letting Android ignore the rotation apps ask for, inverted colours, strong
colours and overlays, and anything that leaves the picture almost black. Everything else applies at once, and so does going
back to normal.

- Only **Keep** keeps a change. Changing the value again starts the time again and still goes back to what you kept last.
- After a restart, screen size, density, inverted colours, Extra Dim and the app's own overlays go back by themselves. Rotation,
  brightness and borders go back as soon as Shizuku or root is available again.
- A touch lock that only opens with a key shows its button until that key has worked once.
- Not covered: render resolution and refresh rate on a Quest, because they only affect the next game you start.

### Saturation without root

The app takes the cheapest way that gets close enough: presets inside Unisoc display chips, Android's grayscale, or a
coloured copy of the whole screen. The copy works for any value but draws everything twice, so it uses more battery and
can slow down games. Protected video hasn't been tested with it yet.

### ADB requests

Under **Privacy**, choose the Wi-Fi networks you trust, from the connected one, those in range and the saved ones. The app stores the BSSIDs of their access points, not just the
name. When Android asks about USB or wireless debugging, the app accepts for good on a trusted access point and rejects
on any other Wi-Fi, or without Wi-Fi. It answers through root, else through Shizuku, else by pressing the button itself.

- It trusts the place, not the computer: at home, **every** computer that asks gets full adb access, also over a cable.
- A saved network that is out of range learns its access point at the first request there.
- Networks without a password can't be trusted. A BSSID can still be faked by someone who also knows the password.
- Requests wait while the device is locked. If the Wi-Fi changed in the meantime, they are rejected.
- Computers you accepted earlier don't ask again, so they aren't blocked on other networks.
- Without root and Shizuku, it needs the location permission and location switched on to recognise the Wi-Fi.

### Home Assistant

Under **Settings → MQTT**, enter your broker. The device then appears in Home Assistant by itself. Off by default.

- Whoever can write to the broker can control the device, including locking, restarting and lifting blocks. Use a login and TLS where you can.
- What Home Assistant's own app already shows starts disabled there if that app is installed.
- **Remove from Home Assistant** deletes the device there. It appears once the connection is off.

### Windows from other devices

Off by default, under **Settings → Automation → Windows from other devices**. It needs the overlay service, no root. Not on headsets.

Send a broadcast to `io.github.bluscream.displaytweaks/.dialog.DialogReceiver`:

| Extra | Meaning |
| :-- | :-- |
| `key` | The key from the settings. It is good for nothing but these windows. |
| `title`, `message` | One of them is required. Long messages scroll. |
| `from` | What the sender calls itself, shown in the window |
| `id` | Any name. The same one replaces an older window, and it comes back in the answer. |
| `buttons` | Up to 3, for example `[{"id":"yes","label":"Yes"}]`. Without any there is a *Close* button. |
| `answer_url` | Where the answer goes, for example a webhook in Home Assistant |
| `image` | Address of a picture |
| `timeout` | Seconds, counted from the arrival of the broadcast |
| `dismissible` | `false`: only a button closes it, not *Back* or a tap outside |
| `wake` | `true`: lights the screen and shows on the lock screen, where everyone can read it. Buttons need an unlock first. |

```sh
am broadcast -n io.github.bluscream.displaytweaks/.dialog.DialogReceiver -a io.github.bluscream.displaytweaks.action.SHOW_DIALOG \
  --es key KEY --es from adb --es title Hello --es message 'Is anyone there?'
```

- The action `...action.CLOSE_DIALOG` with `key` and `id` closes one again, without an answer.
- The **answer** is a `POST` with JSON: `{"id":"door","result":"pressed","button":"yes","label":"Yes","device":"Pixel"}`. `result` can
  also be `dismissed` or `timeout`.
- `answer_url` and `image` only work with hosts that you allowed in the settings. Redirects aren't followed.
- A window waits while the screen is off or locked, during a phone call, while touches are locked and while the app asks whether
  to keep a change. There can be 10 at a time, and they are lost if the app or its service restarts.
- **Calls:** the switch asks for the phone permission. Without it, a call that rings silently isn't noticed. Calls in messengers
  never are.
- While the device sleeps, the `timeout` answer can come late.
- In **Home Assistant**, use `command_broadcast_intent` and write free text as `name:{{ text | urlencode }}:String.urlencoded`.

### VR page for Meta Quest

Only shows up on a Quest 2, Pro, 3 or 3S. Shizuku is enough for everything except the CPU governor, which needs root.

> [!WARNING]
> The page is new. Its switches have only been tested against a simulated headset so far, not by hand on a real one.

| Card | What it does |
| :-- | :-- |
| **Headset** | Proximity sensor off, pause the boundary, allow or block Horizon OS updates, toggle passthrough, sleep |
| **Picture** | Render resolution from 50 to 150 %, refresh rate, foveation |
| **Performance** | CPU and GPU level, no speed boost while charging, Meta's performance overlay, CPU governor (root) |
| **Recording** | Size, bitrate and frame rate |
| **Firmware** | Opens a firmware list for your model (not from Meta) and Meta's own update tool |
| **Shortcuts** | Quest and Android settings screens that Horizon OS hides |

- **A restart of the headset clears** everything on the page except blocked updates.
- **Paused boundary:** nothing warns you about walls and furniture any more.
- **Sensor off:** the headset stays on when you take it off, which drains the battery.
- **Fixed CPU and GPU levels** override part of the heat protection.
- **Updates:** newer versions of Horizon OS protect Meta's updater. If updates are blocked there, the app keeps them
  blocked, because it couldn't block them again. A panic never allows updates; **Restore everything** does if this app
  blocked them and could do it again.
- **In the library**, Meta puts apps from outside its store under *Unknown sources* and shows only their icon.
  [Lightning Launcher](https://github.com/threethan/LightningLauncher) lists this app with the VR apps, with its wide banner.
- Other tools, such as Quest Games Optimizer, can overwrite the same settings when a game starts.

## Good to know

- Tested on a rooted Redmi Note 7 (Android 17) and an unrooted Unisoc T616 tablet (Android 14). Other devices may differ.
- Sound that you made quieter than Android's lowest step stays that quiet until you change it or restart the device, even without the app.
- Use **Restore everything** before you uninstall. Android doesn't let apps clean up after themselves.

> [!NOTE]
> This app was written largely by an AI coding agent (Anthropic's Claude) under the maintainer's direction. Expect rough
> edges; issues are welcome.

## Automation

Send broadcasts to `io.github.bluscream.displaytweaks/.automation.CommandReceiver`. Actions start with
`io.github.bluscream.displaytweaks.action.`

| Action | Extras | Token |
| :-- | :-- | :-- |
| `PANIC` | – | never |
| `UNLOCK_TOUCHES` | – | never |
| `UNDO_DISPLAY` | – | never |
| `LOCK_TOUCHES` | – | yes |
| `NIGHT_MODE` | `on` (switches over without it) | yes |
| `EXTRA_DIM` | `on` | yes |
| `BRIGHTNESS` | `percent` 0–100 | yes |
| `DARK_OVERLAY`, `WHITE_OVERLAY` | `percent` 0–90, 0–60 | yes |
| `COLORS` | `saturation` 0–200; with root also `contrast` 50–150, `boost` 100–200 | yes |
| `KEEP_AWAKE` | `on` | yes |
| `ROTATION` | `mode`: `auto`, `portrait`, `portrait_reverse`, `portrait_sensor`, `landscape`, `landscape_reverse`, `landscape_sensor`, `lock`, `guard` (switches over) | yes |
| `BLOCK` | `what`: `sensors`, `camera`, `microphone`, `location`; `on` | yes |

Send the token from Settings as the extra `token`.

Commands apply at once and without a question, because nobody may be there to answer. With the extra `confirm` set to `true`,
`BRIGHTNESS`, `EXTRA_DIM`, both overlays and, with root, `COLORS` ask on the screen and go back after 15 seconds without an
answer. That needs the overlay service and is refused on headsets. Every other command first undoes a change that still waits
for an answer; `UNDO_DISPLAY` does only that.

```sh
am broadcast -n io.github.bluscream.displaytweaks/.automation.CommandReceiver \
  -a io.github.bluscream.displaytweaks.action.NIGHT_MODE --ez on true --es token TOKEN
```

## Panic

Turns everything off and sets brightness to 50 %. It starts when:

- the device restarts 3 times within 5 minutes
- both volume keys, and any other hardware key pressed before, are held for a second (needs the overlay service;
  Android never shows the power key to apps)
- an app sends the `PANIC` broadcast or opens the activity intent `io.github.bluscream.displaytweaks.action.PANIC`

Restarts and keys also lift privacy blocks. Broadcasts and intents only do that with the token, or if you allow it in
Settings: otherwise any app could unblock the camera.

## Tasker

Display Tweaks is a plugin for Tasker, MacroDroid, Automate and other apps that support Locale plugins.

- **Actions:** every command from the table above. Values may be Tasker variables. Errors arrive in `%errmsg`.
- **Conditions:** night mode is on, touches are locked, an overlay is active.

A saved action contains the token, so save it again after creating a new token.

## Build

```sh
scripts/build.sh                  # unit tests, lint (warnings are errors), debug + release APKs
scripts/deploy.sh <adb serial>    # installs the release APK
```

`build.sh` expects JDK 21 and the Android SDK. On the author's machine it re-runs itself inside a `build-box` distrobox, so
elsewhere adjust `jdk=` or run `./gradlew assembleDebug`. On Windows two unit tests fail, because they need a POSIX shell.

Release signing reads `keystore.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`) from the project root,
or from the path in `KEYSTORE_PROPERTIES`. Without it, release builds are signed with the debug key.

## License

[Unlicense](LICENSE): public domain, do what you like with it.
