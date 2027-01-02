---
title: API and dashboard
description: Access from the network, for browsers, scripts and AI assistants
order: 12
permalink: /api/
---

Other devices can see and change what [Home Assistant](home-assistant.md) can. Off by default. Under **Settings → Access from the
network** there are three switches, and each opens only its own address:

| Switch | Address | For |
| :-- | :-- | :-- |
| **Dashboard** | `https://DEVICE:10001/` | Browsers. Looks like the app. |
| **API** | `https://DEVICE:10001/api/v1/` | Scripts and other apps |
| **MCP** | `https://DEVICE:10001/mcp` | AI assistants |

The app shows the addresses of your device there, and you can choose another port. The switches don't need **Allow automation**, which
is for apps on the same device.

The dashboard forgets the token when you close its tab, unless you switch on **Remember in this browser**. Only do that in a browser that nobody
else uses. **Forget token** ends it.

On **Apps**, the dashboard has a table of everything that is installed. Tap an app to launch it or a page of it, freeze it, mute it and more, as in the app. Tap a heading to sort. The export as JSON or CSV has what the search
leaves.

## Security

- Everything needs the automation token, also while **Require the token** is off. Whoever has it can lift blocks and switch the
  device off. **New one** locks everybody out at once.
- **The connection is encrypted with HTTPS.** The device signs its own certificate, because nobody else can confirm an address at home.
  Browsers warn you for every new address, and some ask again after a while: compare the fingerprint with the one in the app, then go on. Addresses with `http://` don't work.
- **Plain HTTP** is a switch of its own, off by default, for programs that refuse the certificate. Anyone on the way can then read along,
  the token too, so only use it over a VPN such as [Tailscale](https://tailscale.com/).
- Nobody gets in over mobile data, only over Wi-Fi, a cable, your own hotspot or a VPN such as Tailscale.
- Even encrypted, switch it off in networks that aren't yours: everyone who can reach the device sees that something
  answers there, and can recognise it again by its certificate.
- After five wrong tokens, an address has to wait, up to a minute each time.
- Use the IP address of the device, or a name that only exists in private networks: one without a dot, or one that ends in `.local`, `.lan`,
  `.internal`, `.home.arpa` or `.ts.net`. Other names are refused, because websites could use them to get in.
- Pages of other websites can't use it, so a dashboard of your own has to call it from its server.
- The screen size, answers to adb prompts and headset updates can't be changed from there.

Android 17 asks for access to the local network. Without it, no connection arrives. While the device sleeps, answers can take long
or fail.

**How it works:** a small web server inside of the app answers, with a key that Android keeps where no app can read it.

## API

Send the token with every request: `Authorization: Bearer TOKEN`.

| Request | What it does |
| :-- | :-- |
| `GET /api/v1/` | The device, the version of the app, the pages and links |
| `GET /api/v1/controls` | Every control and what it is set to |
| `GET /api/v1/controls/ID` | One control |
| `POST /api/v1/controls/ID` | Changes it, with `{"value": ...}`, and returns it as it is then |
| `GET /api/v1/apps` | The installed apps with version, size and dates |
| `GET /api/v1/apps/PACKAGE` | One app, with what can be changed |
| `GET /api/v1/apps/PACKAGE/targets` | What can be opened in it: the app, its shortcuts and its pages, each with a `link` |
| `POST /api/v1/apps/PACKAGE` | Does something with it, see below |
| `POST /api/v1/apps/icons` | Small icons for up to 60 apps, with `{"packages": [...]}` |
| `POST /api/v1/dialog` | Shows a [window](home-assistant.md) |
| `POST /api/v1/dialog/close` | Closes it again |

`-k` accepts the certificate that the device signed itself.

```sh
curl -k -H "Authorization: Bearer TOKEN" https://192.168.1.5:10001/api/v1/controls
curl -k -H "Authorization: Bearer TOKEN" -H "Content-Type: application/json" \
  -d '{"value": 40}' https://192.168.1.5:10001/api/v1/controls/brightness
```

| `kind` | `value` |
| :-- | :-- |
| `switch`, `light` | `true` or `false` |
| `number` | A number from `min` to `max` |
| `select` | One of `options` |
| `button` | `"press"`, or nothing |
| `lamp` | `true`, `false` or `{"state":"ON","brightness":255,"color":{"r":255,"g":0,"b":0}}` |

For an app, send `{"action": "freeze", "value": true}`. The actions are `freeze`, `mute`, `pauseOthers`, `notifications` (only on a Quest), `scale`, `fps`,
`button` with `link` and `value`, `launch` and `shortcut` with `link`, and `firewall`. Opening something needs the overlay service.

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
claude mcp add --transport http device-tweaks https://192.168.1.5:10001/mcp --header "Authorization: Bearer TOKEN"
```

Many assistants refuse a certificate that a device signed itself, and Claude Code is one of them. Over a VPN, use the switch for plain
HTTP and an address with `http://` for those. It then turns encryption off for the dashboard and the API too.

It has four tools: `list_controls`, `read_controls`, `set_control` and `press_button`. The assistant can press every button except
**Power off**, **Recovery** and **Bootloader**, because nobody could bring the device back from afar. It can still restart it, so let it ask you first.
