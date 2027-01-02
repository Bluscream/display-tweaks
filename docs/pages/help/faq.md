---
title: Questions
description: Short answers to what comes up most
order: 15
permalink: /faq/
---

## The screen is unusable. What now?

Wait 15 seconds without touching anything: a change that you didn't keep goes back. If you kept it, restart
the device three times within 5 minutes. With the overlay service you can also press any other hardware key and then hold both
volume keys for a second. Details: [Safety](safety.md).

## Do I need root?

No. Shizuku is enough for almost everything. Only contrast, colour channels, colour boost, LED control, picture borders and the
CPU governor on a Quest need root. See [Access](access.md).

## Why is a setting missing?

It needs something that your device doesn't have, such as root. See [Access](access.md).

## Why is a switch grey, or does nothing?

- It needs Shizuku, root or Dhizuku, and you haven't allowed that yet. Do so under **Settings**.
- Shizuku stops when the device restarts, unless your version starts itself again. Open it and check that it runs.
- Some switches need one of the app's services. The card then says which one.
- Not every device has the hardware or the Android version for a setting.

## Why does saturation without root use more battery?

The app takes the cheapest way that gets close enough: presets inside Unisoc display chips, Android's grayscale, or a coloured
copy of the whole screen. The copy works for any value but draws everything twice, so it uses more battery and can slow down
games. Protected video hasn't been tested with it yet.

## Does a louder volume harm anything?

It can distort, and it can damage your hearing and small speakers. Start low. The boost ends when the sound moves to another
output, such as headphones.

## My device stays too quiet, even without the app

Sound that you made quieter than Android's lowest step stays that quiet until you change it or restart the device. Alarms get
quieter too.

## What does the app send over the network?

Nothing, unless you enter an MQTT broker or allow hosts for windows. Then it talks only to those. Other devices can only reach the
app if you switch on [access from the network](api.md), and then only with the token. There is no tracking and no
advertising. Links in this help open in your browser.

## Which devices has it been tested on?

A rooted Redmi Note 7 (Android 17) and an unrooted Unisoc T616 tablet (Android 14). Other devices may differ.

## How do I remove the app cleanly?

Use **Settings → Restore everything** first, then uninstall it. Android doesn't let apps clean up after themselves.

## Something doesn't work

[Open an issue](https://github.com/Bluscream/device-tweaks-app/issues) with your device, the Android version, the app version from
**About**, and whether you use Shizuku or root.
