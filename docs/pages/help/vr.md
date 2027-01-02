---
title: Meta Quest
description: The VR page
order: 7
permalink: /vr/
---

Only shows up on a Quest 2, Pro, 3 or 3S. Shizuku is enough for everything except the CPU governor, which needs root.

> **This page is new.** Its switches have only been tested against a simulated headset so far, not by hand on a real one.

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
