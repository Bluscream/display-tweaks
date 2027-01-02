---
title: Meta Quest
description: The VR page
order: 14
permalink: /vr/
---

Only shows up on a Quest 2, Pro, 3 or 3S. Shizuku is enough for everything except the CPU governor, which needs root.

> **This page is new.** Its switches have only been tested against a simulated headset so far, not by hand on a real one.

A restart of the headset clears everything on the page except blocked updates. Other tools, such as Quest Games Optimizer, can overwrite
the same settings when a game starts.

## Headset

- **Proximity sensor off:** the headset thinks that you are wearing it and stays on, which drains the battery.
- **Paused boundary:** nothing warns you about walls and furniture any more.
- **Stationary and roomscale** switch between a small circle and your drawn room. That needs a boundary that you set up already.
- **Horizon OS updates:** off stops Meta's updater until you switch it on again, also after a restart. Apps keep updating. An update that is
  already downloaded can still install itself. Newer versions of Horizon OS protect the updater: there, the switch can't change anything.
  If updates are blocked there already, the app keeps them blocked, because it couldn't block them again. A panic never allows
  updates; **Restore everything** does if this app blocked them and could do it again.

## Picture

Render resolution from 50 to 150 %, refresh rate and foveation, which draws the edges less sharply. Restart the game to be sure that it
applies.

## Performance

CPU and GPU level, no speed boost while charging, Meta's performance overlay and, with root, the CPU governor. A fixed level overrides part
of the heat protection, and a low one makes games stutter.

## Recording

Size, bitrate and frame rate of recordings.

## Firmware

Opens a firmware list for your model, which is not from Meta, and Meta's own update tool. Installing firmware by hand needs a computer or
phone with a USB cable. It can go wrong, and it may undo blocked updates.

## Hidden settings

Opens pages of the Quest's and Android's settings that Horizon OS hides.

## In the library

Meta puts apps from outside its store under *Unknown sources* and shows only their icon.
[Lightning Launcher](https://github.com/threethan/LightningLauncher) lists this app with the VR apps, with its wide banner.
