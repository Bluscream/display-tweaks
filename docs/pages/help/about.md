---
title: About
description: Author, AI tools, research and credits
order: 16
permalink: /about/
---

Screen, sound and device settings that Android hides, limits or never had, in one app and with a way back from each.

## Author

Made by [Bluscream](https://github.com/Bluscream), who decides what the app does and tries it on their own devices. It is in the
public domain under the [Unlicense](https://unlicense.org/): do what you like with it.

- [Source code](https://github.com/Bluscream/device-tweaks-app)
- [Report a problem](https://github.com/Bluscream/device-tweaks-app/issues)

## AI tools

Most of the code and these pages were written by AI, under the author's direction. Expect rough edges.

| Tool | What it did |
| :-- | :-- |
| Claude Opus 5.6, by [Anthropic](https://www.anthropic.com/) | Most of the code, tests, texts and research |
| Claude Fable 5.2 | Checked versions before release, and research |
| Claude Opus 4.8 | How the boundary of a Quest takes commands |
| Gemini Helium and Gemini 4 Hydrogen, by Google | Search for little-known settings |
| [Claude Code](https://github.com/anthropics/claude-code) | The harness that the Claude models worked in |
| [Antigravity](https://antigravity.google) | The harness that the Gemini models worked in |
| [T3 Code](https://github.com/pingdotgg/t3code) | Ran and connected all of them |

## Research

Much of what the app does isn't documented. It was found in Android's source code, in the apps and system files of a Quest, and by
trying it on real devices. Some of the results:

- **Saturation without root:** Android can colour a live copy of the screen. Some Unisoc chips also have presets for it built in.
- **Quieter than the lowest step:** the audio system has a main volume below the one you see. Shizuku may change it.
- **Louder than 100 %:** an effect on the whole output with a limiter reaches most apps, but not some games with low-delay sound.
- **Rotation:** an invisible window of no size can hold a direction. From Android 17, large screens ignore that by default.
- **ADB requests:** Shizuku or root can answer Android's question for you, without pressing its button.
- **Quest:** the boundary takes commands as JSON in a broadcast. Many lists of Quest commands on the web contain keys that do nothing.

## Apps that inspired it

The app does parts of what these do. Many of them do more in their own field.

| App | Author | For |
| :-- | :-- | :-- |
| [Darker](https://play.google.com/store/apps/details?id=com.mlhg.screenfilter) | mlhgdevelopment | Dark overlay |
| [Screen & Notifications Dimmer](https://play.google.com/store/apps/details?id=com.github.ericytsang.screenfilter.app.android) | etsang | Dark overlay |
| [Screen Color Filter](https://play.google.com/store/apps/details?id=com.hardyinfinity.screen.color) | Hardy-infinity | Colour filter |
| [Color Changer Lite](https://play.google.com/store/apps/details?id=mobi.omegacentauri.red) | Omega Centauri Software | Colour filter |
| [Touch Lock](https://play.google.com/store/apps/details?id=com.lockdown.lockedtouchapp) | 90s apps | Touch lock |
| [Caffeine](https://play.google.com/store/apps/details?id=moe.zhs.caffeine) | Akarin | Keep awake tile |
| [Rotation Control](https://play.google.com/store/apps/details?id=org.crape.rotationcontrol) | CrapeMyrtle | Rotation buttons |
| [Rotation](https://play.google.com/store/apps/details?id=com.pranavpandey.rotation) | Pranav Pandey | Rotation by automation |
| [Precise Volume 2.0](https://play.google.com/store/apps/details?id=com.phascinate.precisevolume) | Phascinate | Audio |
| [Ice Box](https://play.google.com/store/apps/details?id=com.catchingnow.icebox) | Ruoxin He | Freezing and shortcuts |
| [Hail](https://github.com/aistra0528/Hail) | aistra0528 | Freezing |
| [Accessibility Button Launcher](https://f-droid.org/packages/com.pedronveloso.a11ybutton/) | [Pedro Veloso](https://github.com/pedronveloso) | Accessibility button |
| [Super Reboot](https://play.google.com/store/apps/details?id=com.bdrm.superreboot) | BINHDRM26 | Power menu |
| [Oculess](https://github.com/ptrpaws/Oculess) | ptrpaws | Quest |
| [Quest Game Tuner](https://github.com/threethan/Quest-Game-Tuner), [Quest Hidden Settings](https://github.com/threethan/QuestHiddenSettings) | threethan | Quest |
| [Quest Games Optimizer](https://anagan79.itch.io/quest-games-optimizer) | anagan79 | Quest |

## Projects that helped the research

| Project | Author | For |
| :-- | :-- | :-- |
| [MetaADBdocs](https://github.com/Estati/MetaADBdocs) | Estati | Quest commands |
| [Web ADB Menu](https://github.com/twhlynch/Web-ADB-Menu) | twhlynch | Quest commands |
| [Quest Toolbox](https://github.com/mitchv2020/QuestToolbox) | mitchv2020 | Quest commands |
| [Oculus Manager](https://github.com/awa-vr/oculus-manager) | awa-vr | Quest commands |
| [YAAS](https://github.com/skrimix/yaas) | skrimix | Boundary and sensor |
| [Passthrough Guard](https://github.com/FrameLinkVR/passthrough-guard) | FrameLinkVR | Passthrough |
| [Lightning Launcher](https://github.com/threethan/LightningLauncher) | threethan | Listing as a VR app |
| [Equalizer314](https://github.com/bearinmindcat/Equalizer314) | bearinmindcat | Louder sound |
| [RootlessJamesDSP](https://github.com/timschneeb/RootlessJamesDSP) | timschneeb | Sound per app |
| [VolumeManager](https://github.com/yume-chan/VolumeManager) | yume-chan | Sound per app |
| [SD Maid SE](https://github.com/d4rken-org/sdmaid-se) | d4rken | Finding buttons in Android's settings |
| [SuperFreezZ](https://gitlab.com/SuperFreezZ/SuperFreezZ) | SuperFreezZ | Freezing without adb |
| [Island](https://github.com/oasisfeng/island) | Oasis Feng | Freezing as device owner |

## Built with

| Part | Author | Licence |
| :-- | :-- | :-- |
| [Shizuku](https://github.com/RikkaApps/Shizuku) | RikkaApps | Apache 2.0 |
| [Dhizuku API](https://github.com/iamr0s/Dhizuku-API) | iamr0s | MIT |
| [AndroidHiddenApiBypass](https://github.com/LSPosed/AndroidHiddenApiBypass) | LSPosed | Apache 2.0 |
| [Eclipse Paho](https://github.com/eclipse-paho/paho.mqtt.java) | Eclipse Foundation | EPL 2.0 or EDL 1.0 |
| [Markdown Renderer](https://github.com/mikepenz/multiplatform-markdown-renderer) | Mike Penz | Apache 2.0 |
| [Jetpack Compose](https://developer.android.com/compose) and AndroidX | Google | Apache 2.0 |
| [Kotlin](https://kotlinlang.org/) | JetBrains | Apache 2.0 |
