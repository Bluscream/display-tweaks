---
title: Access
description: What Shizuku, root, Dhizuku and each service are for
order: 2
permalink: /access/
---

Nothing here is required. Without any access, the app still offers what Android lets every app do. Switch access on under
**Settings** in the app.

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

Settings that your device can't offer are hidden, for example everything that needs root on a device without it. Grey ones can only
be looked at: the device has what they need, but you haven't allowed it yet. If you did, Shizuku may not be running, as after a restart.

Some root managers, such as KernelSU, hide root from an app until you allow it in their own settings. Then the app shows those
settings once you have done that.

## Apps and network

The app can also see which apps are installed, for the Apps page, and use the network, only for the broker and the hosts you
enter, and for the [access from the network](api.md) that you switch on. Nothing else leaves the device, unless you switch on
[access from the network](api.md): whoever has the token can then also read the list of your apps. Notifications show a running connection and apps that a shortcut thawed.

## Which one to choose

- **Shizuku** is enough for most people. Without root it has to be started again after a restart of the device, unless your
  version does that by itself.
- **Root** isn't needed for anything that Shizuku can do.
- **Dhizuku** makes an app the owner of the device. Setting that up needs a device without accounts, so read its guide first.
- The **services** only run when you switch them on. Each does one job, so you can leave out what you don't use.

**How it works:** Shizuku and root let the app run the same commands that a computer could run over adb, and Dhizuku lends it the rights of a device
owner.
