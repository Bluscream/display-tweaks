---
title: Home Assistant
description: MQTT, and windows from other devices
order: 11
permalink: /home-assistant/
---

## As a device, through MQTT

Under **Settings → MQTT**, enter your broker. The device then appears in Home Assistant by itself. Off by default.

- Whoever can write to the broker can control the device, including locking, restarting and lifting blocks. Use a login and TLS where you can.
- The flashlight appears as a light. With root, so does the notification LED, in colour if it has red, green and blue.
- It shows the blocks, brightness, overlays, tweaks, and buttons to wake, lock or restart the device. The screen size, answers to adb
  prompts and headset updates can't be changed from there. While the device sleeps, it can show as unavailable.
- What Home Assistant's own app already shows starts disabled there if that app is installed.
- **Remove from Home Assistant** deletes the device there. It appears once the connection is off.

**How it works:** one message describes the device with all its controls, and then each control has an address for its state and one for orders.

## Windows from other devices

Off by default, under **Settings → Automation → Windows from other devices**. It needs the overlay service, no root. Not on headsets.

Send a broadcast to `io.github.bluscream.devicetweaks/.dialog.DialogReceiver`:

| Extra | Meaning |
| :-- | :-- |
| `key` | The key from the settings. It is good for nothing but these windows. |
| `title`, `message` | One of them is required. Long messages scroll. |
| `from` | What the sender calls itself, shown in the window |
| `id` | Any name. The same one replaces an older window, and it comes back in the answer. |
| `buttons` | Up to 3, for example `[{"id":"yes","label":"Yes"}]`. Without any there is a *Close* button. |
| `answer_url` | Where the answer goes, for example a webhook in Home Assistant |
| `image` | Address of a picture |
| `timeout` | Seconds, counted from the arrival of the broadcast |
| `dismissible` | `false`: only a button closes it, not *Back* or a tap outside |
| `wake` | `true`: lights the screen and shows on the lock screen, where everyone can read it. Buttons need an unlock first. |

```sh
am broadcast -n io.github.bluscream.devicetweaks/.dialog.DialogReceiver -a io.github.bluscream.devicetweaks.action.SHOW_DIALOG \
  --es key KEY --es from adb --es title Hello --es message 'Is anyone there?'
```

- The action `...action.CLOSE_DIALOG` with `key` and `id` closes one again, without an answer.
- The **answer** is a `POST` with JSON: `{"id":"door","result":"pressed","button":"yes","label":"Yes","device":"Pixel"}`. `result` can
  also be `dismissed` or `timeout`.
- `answer_url` and `image` only work with hosts that you allowed in the settings. Redirects aren't followed.
- A window waits while the screen is off or locked, during a phone call, while touches are locked and while the app asks whether
  to keep a change. There can be 10 at a time, and they are lost if the app or its service restarts.
- **Calls:** the switch asks for the phone permission. Without it, a call that rings silently isn't noticed. Calls in messengers
  never are.
- While the device sleeps, the `timeout` answer can come late.
- In **Home Assistant**, use `command_broadcast_intent` and write free text as `{% raw %}name:{{ text | urlencode }}:String.urlencoded{% endraw %}`.

**How it works:** the overlay service shows the window above every app and sends your answer as a web request.
