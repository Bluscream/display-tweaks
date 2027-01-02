---
title: Tweaks
description: Settings that Android buries, and the power menu
order: 7
permalink: /tweaks/
---

They need Shizuku or root. **Restore everything** puts them back: [Safety](safety.md#restore-everything).

## Screen

- **Display timeout:** Android has no "never". *Infinite* is the longest it can store, almost 25 days without a touch.
- **Keep awake tile:** keeps the screen on for 5 minutes. More taps in a row make it 10, 30 or endless. A later tap or turning the
  screen off ends it. It needs the overlay service.
- **Status bar icons:** hides the ones that you choose.

## Touch and gestures

How long a touch has to last to count as holding, and what pressing the power button twice does. With gesture navigation, also how wide the
edges are for going back.

## Notifications

Whether notifications pop up over other apps, and for how long an app stays quiet after you swiped one up.

## Power and radios

When the battery saver starts and what it may change, and what airplane mode turns off.

## Apps

- **Split screen for every app**, also those that don't want it. Some look broken then.
- **Freeform windows** need a restart of the device.
- **Stop apps that start many background processes:** switch this off if Android keeps ending terminal apps such as Termux.

## Power menu

Restarts the device or only a part of it: recovery, bootloader, the launcher or the system UI. You can put it on the home screen.

**Replace the device's power menu:** Android's own menu closes as soon as it opens, and this one appears. It still opens Android's, for
emergency calls and everything else there. On the lock screen it only offers to power off or reboot.
