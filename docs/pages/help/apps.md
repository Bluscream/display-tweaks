---
title: Apps
description: Freezing, shortcuts, the accessibility button and settings per app
order: 9
permalink: /apps/
---

## Freezing and shortcuts

- **Launch** opens the app, one of its shortcuts or a single page of it, also while it is frozen.
- A **frozen** app can't run and vanishes from the home screen. Freezing needs Shizuku, root or Dhizuku.
- Its **shortcut** unfreezes it, opens it, and freezes it again when the screen turns off.
- Be careful with apps that came with the device: others may stop working without them. If the device no longer starts properly, only a
  computer with adb can undo it.
- The **accessibility button** is Android's button in the navigation bar. With several things on it, you choose each time, the last one
  first.
- Shortcut and button can open the app, one of its own shortcuts or a single page of it.
- **Firewall** opens Shizuku-Next's firewall and searches for the app there. Blocked apps get a pill in the list.

**How it works:** `pm disable-user` switches an app off and keeps its data, and a small service freezes it again when Android reports that the screen
is off.

## Settings for this app

Need Shizuku or root.

- **May pause other sound:** off lets its sound play along with your music. Some apps keep pausing it on newer versions of Android.
- **Mute this app** silences only this one.
- **Render resolution and frames per second:** lower values save power and heat in games. Restart the game to be sure that they apply.

**How it works:** Android keeps a list of what each app may do, so `cmd appops set APP PLAY_AUDIO ignore` mutes it without the app noticing, and the
limits for games are Android's own game mode.
