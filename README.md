# Display Tweaks

Android app (12 and newer) for screen settings that are buried, limited or missing: resolution and density with
automatic undo, darker and brighter than the slider allows, colours, night mode, touch lock, privacy switches and
hidden system settings.

It works through **Shizuku** or **root (Magisk)**. Contrast, colour channels, colour boost and LED
control need root.

## Automation

Send broadcasts to `io.github.bluscream.displaytweaks/.automation.CommandReceiver`. Actions start with
`io.github.bluscream.displaytweaks.action.`

| Action | Extras | Token |
| :-- | :-- | :-- |
| `PANIC` | – | never |
| `UNLOCK_TOUCHES` | – | never |
| `UNDO_DISPLAY` | – | never |
| `LOCK_TOUCHES` | – | yes |
| `NIGHT_MODE` | `on` (switches over without it) | yes |
| `EXTRA_DIM` | `on` | yes |
| `BRIGHTNESS` | `percent` 0–100 | yes |
| `DARK_OVERLAY`, `WHITE_OVERLAY` | `percent` 0–90, 0–60 | yes |
| `COLORS` | `saturation` 0–200; with root also `contrast` 50–150, `boost` 100–200 | yes |
| `BLOCK` | `what`: `sensors`, `camera`, `microphone`, `location`; `on` | yes |

Send the token from Settings as the extra `token`.

```sh
am broadcast -n io.github.bluscream.displaytweaks/.automation.CommandReceiver \
  -a io.github.bluscream.displaytweaks.action.NIGHT_MODE --ez on true --es token TOKEN
```

## Panic

Turns everything off and sets brightness to 50 %. It starts when:

- the device restarts 3 times within 5 minutes
- both volume keys, and any other hardware key pressed before, are held for a second (needs the overlay service;
  Android never shows the power key to apps)
- an app sends the `PANIC` broadcast or opens the activity intent `io.github.bluscream.displaytweaks.action.PANIC`

Restarts and keys also lift privacy blocks. Broadcasts and intents only do that with the token, or if you allow it in
Settings: otherwise any app could unblock the camera.

## Tasker

Display Tweaks is a plugin for Tasker, MacroDroid, Automate and other apps that support Locale plugins.

- **Actions:** every command from the table above. Values may be Tasker variables. Errors arrive in `%errmsg`.
- **Conditions:** night mode is on, touches are locked, an overlay is active.

A saved action contains the token, so save it again after creating a new token.

## Build

`scripts/build.sh` runs tests, lint and both builds. `scripts/deploy.sh <adb serial>` installs the release APK.

## Before uninstalling

Use **Settings → Restore everything**. Android gives apps no chance to clean up after themselves.
