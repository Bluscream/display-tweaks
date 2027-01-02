---
title: ADB requests
description: Answering them by trusted Wi-Fi
order: 13
permalink: /adb/
---

Off by default. Under **Privacy**, choose the Wi-Fi networks you trust, from the connected one, those in range and the saved
ones. The app stores the BSSIDs of their access points, not just the name. When Android asks about USB or wireless debugging, the app accepts for good on a trusted access point and rejects
on any other Wi-Fi, or without Wi-Fi. It answers through root, else through Shizuku, else by pressing the button itself.

- It trusts the place, not the computer: at home, **every** computer that asks gets full adb access, also over a cable.
- A saved network that is out of range learns its access point at the first request there.
- Networks without a password can't be trusted. A BSSID can still be faked by someone who also knows the password.
- Requests wait while the device is locked. If the Wi-Fi changed in the meantime, they are rejected.
- Computers you accepted earlier don't ask again, so they aren't blocked on other networks.
- Without root and Shizuku, it needs the location permission and location switched on to recognise the Wi-Fi.

**How it works:** a service reads the prompt and compares the Wi-Fi, and then a small program with the rights of Shizuku or root calls the same
function as the button in the prompt:

```java
Object binder = Class.forName("android.os.ServiceManager").getMethod("getService", String.class).invoke(null, "adb");
Object adb = Class.forName("android.debug.IAdbManager$Stub").getMethod("asInterface", IBinder.class).invoke(null, binder);
Class.forName("android.debug.IAdbManager").getMethod("denyDebugging").invoke(adb);
```
