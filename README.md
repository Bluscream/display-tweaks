# Display Tweaks

Android app (12 and newer) for screen settings that are buried, limited or missing: resolution and density with
automatic undo, darker and brighter than the slider allows, colours, night mode, touch lock, privacy switches and
hidden system settings.

It works through **Shizuku** or **root (Magisk)**. Colours, colour boost and LED control need root.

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
| `COLORS` | `saturation` 0–200, `contrast` 50–150, `boost` 100–200 | yes |
| `BLOCK` | `what`: `sensors`, `camera`, `microphone`, `location`; `on` | yes |

`PANIC` removes overlays, touch lock, night mode, Extra Dim, inversion, colour changes and any resolution or density
override, and sets brightness to 50 %. It never unblocks a sensor. Send the token from Settings as the extra `token`.

```sh
am broadcast -n io.github.bluscream.displaytweaks/.automation.CommandReceiver \
  -a io.github.bluscream.displaytweaks.action.NIGHT_MODE --ez on true --es token TOKEN
```

## Build

`scripts/build.sh` runs tests, lint and both builds. `scripts/deploy.sh <adb serial>` installs the release APK.

## Before uninstalling

Use **Settings → Restore everything**. Android gives apps no chance to clean up after themselves.
