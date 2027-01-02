---
title: Audio
description: Louder and quieter than Android allows
order: 8
permalink: /audio/
---

## Beyond the volume

- **Below 0** everything gets quieter than Android's lowest step, alarms and ringtones too. That needs Shizuku or root. It stays until you
  change it or restart the device.
- **Above 0** it gets louder than 100 %, mostly where it was quiet. Some games don't change. The boost ends with the app, and whenever
  the sound moves to another device, such as headphones.

Loud sound can damage your hearing and small speakers. Start low, and don't use a boost with headphones for long.

**How it works:** quieter lowers the main volume of Android's mixer, which normally stays at full, and louder puts an effect with a limiter on
everything that plays:

```java
// Session 0 is everything that plays.
DynamicsProcessing effect = new DynamicsProcessing(0);
effect.setInputGainAllChannelsTo(6f); // decibels
effect.setEnabled(true);
```

## Sound

Mono, the balance between left and right, and what happens when you plug in a charger. Needs Shizuku or root.

**How it works:** settings such as `master_mono` and `master_balance`.
