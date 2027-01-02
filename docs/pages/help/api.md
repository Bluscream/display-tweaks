---
title: API and dashboard
description: Access from the network, for browsers, scripts and AI assistants
order: 6
permalink: /api/
---

Other devices can see and change what [Home Assistant](home-assistant.md) can. Off by default. Under **Settings → Access from the
network** there are three switches, and each opens only its own address:

| Switch | Address | For |
| :-- | :-- | :-- |
| **Dashboard** | `http://DEVICE:10001/` | Browsers. Looks like the app. |
| **API** | `http://DEVICE:10001/api/v1/` | Scripts and other apps |
| **MCP** | `http://DEVICE:10001/mcp` | AI assistants |

The app shows the addresses of your device there, and you can choose another port. The switches don't need **Allow automation**, which
is for apps on the same device.

## Security

- Everything needs the automation token, also while **Require the token** is off. Whoever has it can lift blocks and switch the
  device off. **New one** locks everybody out at once.
- **The connection isn't encrypted.** Anyone on the way can read along, the token too. Use it only in your home network or over a VPN such as
  [Tailscale](https://tailscale.com/), and switch it off in other Wi-Fi.
- After five wrong tokens, an address has to wait, up to a minute each time.
- Use the IP address of the device, or a name that only exists in private networks: one without a dot, or one that ends in `.local`, `.lan`,
  `.internal`, `.home.arpa` or `.ts.net`. Other names are refused, because websites could use them to get in.
- Pages of other websites can't use it, so a dashboard of your own has to call it from its server.
- The screen size, answers to adb prompts and headset updates can't be changed from there.

Android 17 asks for access to the local network. Without it, no connection arrives. While the device sleeps, answers can take long
or fail.

## API

Send the token with every request: `Authorization: Bearer TOKEN`.

| Request | What it does |
| :-- | :-- |
| `GET /api/v1/` | The device, the version of the app, the pages and links |
| `GET /api/v1/controls` | Every control and what it is set to |
| `GET /api/v1/controls/ID` | One control |
| `POST /api/v1/controls/ID` | Changes it, with `{"value": ...}`, and returns it as it is then |
| `POST /api/v1/dialog` | Shows a [window](home-assistant.md) |
| `POST /api/v1/dialog/close` | Closes it again |

```sh
curl -H "Authorization: Bearer TOKEN" http://192.168.1.5:10001/api/v1/controls
curl -H "Authorization: Bearer TOKEN" -H "Content-Type: application/json" \
  -d '{"value": 40}' http://192.168.1.5:10001/api/v1/controls/brightness
```

| `kind` | `value` |
| :-- | :-- |
| `switch`, `light` | `true` or `false` |
| `number` | A number from `min` to `max` |
| `select` | One of `options` |
| `button` | `"press"`, or nothing |
| `lamp` | `true`, `false` or `{"state":"ON","brightness":255,"color":{"r":255,"g":0,"b":0}}` |

- A control with `"available": false` can't be read now, mostly because Shizuku, root or Dhizuku is missing. `value` is also `null` for a
  setting that has a value without a name here.
- Changes apply at once and without a question. A change that still waits for an answer on the screen is undone first.
- Errors come as `{"error": "..."}`: `400` for a wrong value, `401` for a wrong token, `404` for something that doesn't exist or is
  switched off, `429` after too many wrong tokens and `500` when the device couldn't do it.
- **Windows** also need to be allowed in the settings, and their own `key` in the body, next to the same names as in the broadcast.
  `buttons` can be a list.

## MCP

Add the address to your assistant as a server of the type *Streamable HTTP*, with the header `Authorization: Bearer TOKEN`. In Claude
Code:

```sh
claude mcp add --transport http device-tweaks http://192.168.1.5:10001/mcp --header "Authorization: Bearer TOKEN"
```

It has four tools: `list_controls`, `read_controls`, `set_control` and `press_button`. The assistant can use every button, also the one
that switches the device off, so let it ask you first.
