---
title: Safety
description: The question after a change, panic and restoring everything
order: 3
permalink: /safety/
---

## Changes that ask

A change that could make the screen unusable asks *Keep this change?* and is undone after 15 seconds without an answer, also if the
app crashes, the screen turns off or the device restarts.

It asks for: resolution, density, borders, zoom, a fixed rotation, letting Android ignore the rotation apps ask for, inverted colours, strong
colours and overlays, and anything that leaves the picture almost black. Everything else applies at once, and so does going
back to normal.

- Only **Keep** keeps a change. Changing the value again starts the time again and still goes back to what you kept last.
- After a restart, screen size, density, inverted colours, Extra Dim and the app's own overlays go back by themselves. Rotation,
  brightness and borders go back as soon as Shizuku or root is available again.
- A touch lock that only opens with a key shows its button until that key has worked once.
- Not covered: render resolution and refresh rate on a Quest, because they only affect the next game you start.

**How it works:** a small script in the shell waits a few seconds longer than the question and then puts the old value back, unless **Keep** has
deleted the file that it looks for; so it also works when the app crashes.

## Panic

Turns everything off and sets brightness to 50 %. It starts when:

- the device restarts 3 times within 5 minutes
- both volume keys, and any other hardware key pressed before, are held for a second (needs the overlay service;
  Android never shows the power key to apps)
- an app sends the `PANIC` broadcast or opens the activity intent `io.github.bluscream.devicetweaks.action.PANIC`

Restarts and keys also lift privacy blocks. Broadcasts and intents only do that with the token, or if you allow it in
Settings: otherwise any app could unblock the camera.

**How it works:** the overlay service hears the keys before any other app, and restarts are counted in storage that Android can read before you
unlock.

## Settings as a file

**Settings → Settings as a file** saves your choices, for another device or after a new installation. Keys and passwords aren't in
the file, so enter those again. With **Ex-/Import with secrets** on, saving also writes the automation token, the key for windows
and the MQTT password in plain text, and loading takes them over. Whoever gets such a file can control the device and use the
broker, so delete it afterwards. The switch is off again after the app restarts.

On the same model, the file also brings along what was set before the app changed it, so that **Restore everything** still works
there. That only happens while the app on the receiving device hasn't changed anything itself.

Only load a file that you saved yourself: it can switch on MQTT, automation, windows from other devices and the answers to ADB requests. The app lists those
before it loads anything. Access from the network stays off on another model, so switch it on there yourself. Trusted Wi-Fi networks whose access
point isn't known yet are left out. The file also names your broker, trusted Wi-Fi networks and frozen apps, so don't share it.

## Restore everything

**Settings → Restore everything** puts back every setting that the app changed. Use it before you uninstall, because Android
doesn't let apps clean up after themselves.

**How it works:** before the first change of a setting, the app writes down its value, and here it writes that back.
