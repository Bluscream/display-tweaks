---
title: Touch Lock
description: Ignoring touches until you unlock
order: 5
permalink: /touch-lock/
---

## Lock touches

Keeps the screen on and ignores touches until you hold the unlock key or the floating button. That is for videos, cleaning the screen or
small children. The power button turns the screen off and ends the lock. It needs the overlay service.

**How it works:** the overlay service lays an invisible window over everything, which takes every touch and asks Android to keep the screen on.

## Unlock with

- Choose a hardware key, or keep the **floating button**. Hold either for a moment.
- Without a key, the button is always there. With a new key, it stays until that key has unlocked the screen once, so that you can't
  lock yourself out.

**How it works:** an accessibility service hears hardware keys before other apps, so it can wait until yours has been down for 0.8 seconds.

## At the display timeout

While touches are locked, the screen stays on. At the usual display timeout it can dim to the minimum, to save power.

**How it works:** the invisible window may set the brightness while it is shown, so your own setting stays as it is.
