<p align="center">
  <img src="docs/banner.png" alt="Device Tweaks: settings Android hides, limits or never had" width="100%">
</p>

<p align="center">
  <a href="https://github.com/Bluscream/device-tweaks-app/releases/latest"><img alt="Latest release" src="https://img.shields.io/github/v/release/Bluscream/device-tweaks-app?logo=android&color=FFB95C"></a>
  <a href="https://github.com/Bluscream/device-tweaks-app/releases"><img alt="Downloads" src="https://img.shields.io/github/downloads/Bluscream/device-tweaks-app/total?color=FFB95C"></a>
  <img alt="Android 12+" src="https://img.shields.io/badge/Android-12%2B-3DDC84?logo=android&logoColor=white">
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white">
  <img alt="Shizuku or root" src="https://img.shields.io/badge/works%20with-Shizuku%20or%20root-4C6EF5">
  <a href="LICENSE"><img alt="Unlicense" src="https://img.shields.io/github/license/Bluscream/device-tweaks-app"></a>
</p>

An Android app for settings that are buried, limited or missing: resolution and density with automatic undo, darker, brighter,
louder and quieter than the sliders allow, colours, rotation, touch lock, privacy switches, freezing apps, a power menu,
automation and Meta Quest headsets. It was called Display Tweaks until version 0.2.

> [!IMPORTANT]
> If you still have **Display Tweaks**: Android sees the two as different apps. Press **Restore everything** there and uninstall it before you
> install Device Tweaks, because the new app can't undo what the old one changed.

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
> **Version 1.0 isn't released yet.** Until then, the downloads below still have Display Tweaks 0.2.
>
> <img align="right" width="150" src="docs/fdroid-qr.png" alt="QR code: add the F-Droid repository">
>
> ### [F-Droid](https://fdroid.link/#https://fdroid.minopia.de/fdroid/repo?fingerprint=6F9F2C2D1C3961C60CDD524F8C23538EE2D1455379D4BD7A6E6CF527E416C949) (recommended)
>
> Scan the code or [open this link](https://fdroid.link/#https://fdroid.minopia.de/fdroid/repo?fingerprint=6F9F2C2D1C3961C60CDD524F8C23538EE2D1455379D4BD7A6E6CF527E416C949) on your device, tap **Add repository**, then install **Device Tweaks**. F-Droid tells you about updates.
>
> ### [Obtainium](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/Bluscream/device-tweaks-app)
>
> [Add Device Tweaks](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/Bluscream/device-tweaks-app) to get updates straight from GitHub.
>
> ### [APK](https://github.com/Bluscream/device-tweaks-app/releases/latest)
>
> Download `device-tweaks-<version>.apk`, open it and allow installing from that source. You have to update it yourself.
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
- **Dashboard, API and MCP** for browsers, scripts and AI assistants in your network. Off by default, and always with a token.
- **Windows from other devices:** Home Assistant or adb can show a message with buttons and a picture over any app, and hears
  which button you pressed.
- **VR page** on Meta Quest headsets: render resolution, refresh rate, performance levels, boundary, sensor and more.
- **Reset circles** next to every slider.
- **Quick Settings tiles**, a **Tasker / Locale plugin** (tested with Automate) and broadcasts.
- **Panic** and **Restore everything** put your settings back.

## Help

The same pages are in the app, under **Help** and **About**.

| Page | What is in it |
| :-- | :-- |
| [Getting started](docs/pages/help/index.md) | Installing, access and the first steps |
| [Access](docs/pages/help/access.md) | What Shizuku, root, Dhizuku and each service are for |
| [Safety](docs/pages/help/safety.md) | The question after a change, panic and restoring everything |
| [Display](docs/pages/help/display.md) | Resolution, rotation, brightness, colours and night mode |
| [Touch Lock](docs/pages/help/touch-lock.md) | Ignoring touches until you unlock |
| [Privacy](docs/pages/help/privacy.md) | Blocks for camera, microphone, location and sensors |
| [Tweaks](docs/pages/help/tweaks.md) | Settings that Android buries, and the power menu |
| [Audio](docs/pages/help/audio.md) | Louder and quieter than Android allows |
| [Apps](docs/pages/help/apps.md) | Freezing, shortcuts, the accessibility button and settings per app |
| [Automation](docs/pages/help/automation.md) | Broadcasts, Tasker and other automation apps |
| [Home Assistant](docs/pages/help/home-assistant.md) | MQTT, and windows from other devices |
| [API and dashboard](docs/pages/help/api.md) | Access from the network, for browsers, scripts and AI assistants |
| [ADB requests](docs/pages/help/adb.md) | Answering them by trusted Wi-Fi |
| [Meta Quest](docs/pages/help/vr.md) | The VR page |
| [Questions](docs/pages/help/faq.md) | Short answers to what comes up most |
| [About](docs/pages/help/about.md) | Author, AI tools, research and credits |

> [!NOTE]
> This app was written largely by an AI coding agent (Anthropic's Claude) under the maintainer's direction. Expect rough
> edges; issues are welcome. Which tools, and whose ideas: [About](docs/pages/help/about.md).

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
