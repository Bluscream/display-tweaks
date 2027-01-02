---
title: Tweaks
description: Settings that Android buries, and the power menu
order: 7
permalink: /tweaks/
---

They need Shizuku or root. **Restore everything** puts them back: [Safety](safety.md#restore-everything).

## Screen

- **Display timeout:** Android has no "never". *Infinite* is the longest it can store, almost 25 days without a touch.
- **Keep awake tile:** keeps the screen on for 5 minutes. More taps in a row make it 10, 30 or endless. A later tap or turning the
  screen off ends it. It needs the overlay service.
- **Status bar icons:** hides the ones that you choose.

**How it works:** each switch is a value in one of Android's tables, for example `settings put system screen_off_timeout 600000`, and the keep awake
tile is a window of one pixel that asks for the screen to stay on.

## Touch and gestures

How long a touch has to last to count as holding, and what pressing the power button twice does. With gesture navigation, also how wide the
edges are for going back.

**How it works:** settings such as `long_press_timeout` and `back_gesture_inset_scale_left`.

## Notifications

Whether notifications pop up over other apps, and for how long an app stays quiet after you swiped one up.

**How it works:** the settings `heads_up_notifications_enabled` and `heads_up_snooze_length_ms`.

## Power and radios

When the battery saver starts and what it may change, and what airplane mode turns off.

**How it works:** `low_power_trigger_level` is the battery level, and `airplane_mode_radios` a list of what airplane mode turns off.

## Apps

- **Split screen for every app**, also those that don't want it. Some look broken then.
- **Freeform windows** need a restart of the device.
- **Stop apps that start many background processes:** switch this off if Android keeps ending terminal apps such as Termux.

**How it works:** settings for developers, such as `force_resizable_activities` and `settings_enable_monitor_phantom_procs`.

## Power menu

Restarts the device or only a part of it: recovery, bootloader, the launcher or the system UI. You can put it on the home screen.

**Replace the device's power menu:** Android's own menu closes as soon as it opens, and this one appears. It still opens Android's, for
emergency calls and everything else there. On the lock screen it only offers to power off or reboot.

**How it works:** Android has no setting for this, so a service notices that the menu opens, presses Back and opens this one:

```java
@Override
public void onAccessibilityEvent(AccessibilityEvent event) {
    if (!String.valueOf(event.getClassName()).toLowerCase().contains("globalactions")) return;
    performGlobalAction(GLOBAL_ACTION_BACK);
    startActivity(menu);
}
```
