---
title: Automation
description: Broadcasts, Tasker and other automation apps
order: 10
permalink: /automation/
---

Off by default. Switch it on under **Settings → Automation**, where you also find the token.

## Broadcasts

Send broadcasts to `io.github.bluscream.devicetweaks/.automation.CommandReceiver`. Actions start with
`io.github.bluscream.devicetweaks.action.`

| Action | Extras | Token |
| :-- | :-- | :-- |
| `PANIC` | none | never |
| `UNLOCK_TOUCHES` | none | never |
| `UNDO_DISPLAY` | none | never |
| `LOCK_TOUCHES` | none | yes |
| `NIGHT_MODE` | `on` (switches over without it) | yes |
| `EXTRA_DIM` | `on` | yes |
| `BRIGHTNESS` | `percent` 0 to 100 | yes |
| `DARK_OVERLAY`, `WHITE_OVERLAY` | `percent` 0 to 90, 0 to 60 | yes |
| `COLORS` | `saturation` 0 to 200; with root also `contrast` 50 to 150, `boost` 100 to 200 | yes |
| `KEEP_AWAKE` | `on` | yes |
| `ROTATION` | `mode`: `auto`, `portrait`, `portrait_reverse`, `portrait_sensor`, `landscape`, `landscape_reverse`, `landscape_sensor`, `lock`, `guard` (switches over) | yes |
| `BLOCK` | `what`: `sensors`, `camera`, `microphone`, `location`; `on` | yes |

Those with *never* also work while automation is off, because they only make the screen usable again. Send the token from Settings as the
extra `token`.

Commands apply at once and without a question, because nobody may be there to answer. With the extra `confirm` set to `true`,
`BRIGHTNESS`, `EXTRA_DIM`, both overlays and, with root, `COLORS` ask on the screen and go back after 15 seconds without an
answer. That needs the overlay service and is refused on headsets. Every other command first undoes a change that still waits
for an answer; `UNDO_DISPLAY` does only that.

```sh
am broadcast -n io.github.bluscream.devicetweaks/.automation.CommandReceiver \
  -a io.github.bluscream.devicetweaks.action.NIGHT_MODE --ez on true --es token TOKEN
```

**How it works:** a broadcast is a message between apps, so any app can send one, and the receiver compares the token before it does anything.

## Tasker and similar apps

Device Tweaks is a plugin for Tasker, MacroDroid, Automate and other apps that support Locale plugins.

- **Actions:** every command from the table above. Values may be Tasker variables. Errors arrive in `%errmsg`.
- **Conditions:** night mode is on, touches are locked, an overlay is active.

A saved action contains the token, so save it again after creating a new token.

## More

- From other devices, without adb: [API and dashboard](api.md)
- Windows with buttons on this device, sent from elsewhere: [Home Assistant](home-assistant.md)
- What `PANIC` does: [Safety](safety.md)
