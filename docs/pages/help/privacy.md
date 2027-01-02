---
title: Privacy
description: Blocks for camera, microphone, location and sensors
order: 6
permalink: /privacy/
---

## Quick blocks

Android's own switches. They block every app until you switch them off, and need Shizuku or root. **All sensors** includes motion, light,
camera and microphone. The tiles put them into Android's Quick Settings.

A [panic](safety.md#panic) can lift them.

**How it works:** the same switches as Android's own tiles, for example `cmd sensor_privacy enable 0 camera`; apps then see black and hear silence
instead of getting an error.

## Strict blocks

Set as device owner through Dhizuku. Apps and Quick Settings can't lift these, only this page can. They stay on after a restart.

**How it works:** rules that companies can set for their devices, such as `no_bluetooth`, which Android enforces itself.

## More privacy

Android's settings for private notifications on the lock screen, the note when an app reads the clipboard, and searching for Wi-Fi and
Bluetooth while they are off. Apps can use that search to find out where you are.

**How it works:** settings such as `clipboard_show_access_notifications` and `wifi_scan_always_enabled`.

## Answering ADB requests

They have a page of their own: [ADB requests](adb.md).
