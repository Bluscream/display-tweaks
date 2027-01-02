---
title: Display
description: Resolution, rotation, brightness, colours and night mode
order: 4
permalink: /display/
---

Changes that could make the screen unusable ask whether to keep them: [Safety](safety.md).

## Resolution, density and refresh rate

Needs Shizuku or root.

- A **lower resolution** saves power and can make games faster. The percentages change the density along with it, so everything stays
  the same size.
- A **higher density** makes everything larger. The smallest width says how much room apps have: tablets start at 600.
- The **refresh rate** is only shown. Choosing one isn't built yet.

**How it works:** `wm size` and `wm density` make Android draw for a panel of another size and scale the result.

## Rotation

Needs Shizuku or root. The directions by sensor also need the overlay service.

- **Guard** also turns apps that only support one direction, such as the home screen. Some look odd or get cut off. The directions by
  sensor always have it.
- **Don't let apps turn the screen:** apps that only support another direction get bars around them instead.
- **Buttons as a notification** turn the screen from the notification shade, at once and without a question. You choose which ones.

**How it works:** a fixed direction is the setting `user_rotation` and the guard is `wm fixed-to-user-rotation`, but a direction by sensor has no
setting, so the overlay service holds an invisible window that asks for it:

```java
// In an accessibility service. Android follows the topmost window that asks for a direction.
WindowManager.LayoutParams params = new WindowManager.LayoutParams(0, 0,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
        PixelFormat.TRANSLUCENT);
params.screenOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE;
getSystemService(WindowManager.class).addView(new View(this), params);
```

## Size of the picture

**Enlarge** zooms past the edges of the screen, so that the outermost part is cut off, for example a damaged edge. The navigation
buttons keep their size. It needs the overlay service. Without root, Android draws an orange frame around the picture. It isn't offered on
headsets.

**Shrink** leaves black borders, for example around a cracked or covered edge. The notch no longer counts, so leave a top border if
something is hidden behind it. It needs root.

**How it works:** **Enlarge** is Android's magnifier for poor eyesight, set to a few percent, and **Shrink** tells Android that the panel has a notch
along its edges that has to be covered in black.

## Brightness

- The **buttons** below the slider also turn off automatic brightness and the overlays. The lowest one adds Extra Dim, the highest one
  boosts the picture.
- **Extra Dim** is Android's own way below the minimum. The **dark overlay** goes further and needs the overlay service.
- **Colour boost** lifts everything but white, which can't get brighter. It needs root.
- The **white overlay** works without root, but washes the picture out.

**How it works:** the slider and Extra Dim are settings of Android, the overlays are windows that let every touch through, and the boost multiplies
all colours in Android's graphics system.

## Colours

- The **preset** is built into Unisoc display chips and only shows up there. It needs no root and no extra battery. *Muted* takes away
  about a quarter of the colour and is slightly warmer, *Vivid* adds a little.
- **Saturation** works without root. The app takes the cheapest way that gets close enough: the display chip, Android's grayscale, or a
  coloured copy of the screen. The copy uses more battery and can slow down games.
- **Contrast, red, green and blue** need root.

**How it works:** with root, one table of numbers changes every colour of the screen; without it, the app lays a live copy of the screen on top and
changes only that, which is why everything is drawn twice.

## Colour filter

Lays a coloured film over the screen, without root. Black gets coloured too, so it looks best at low intensity. It needs the overlay
service.

**How it works:** the same kind of window as the dark overlay, in another colour.

## Night light

Android's own warmer colours for the evening. Needs Shizuku or root.

**How it works:** the settings `night_display_activated` and `night_display_color_temperature`, in kelvin.

## Colour correction

Android's help for colour blindness, and inverted colours. Needs Shizuku or root.

**How it works:** the settings `accessibility_display_daltonizer` and `accessibility_display_inversion_enabled`.

## Night mode

One switch for the night. It turns on the parts that you chose and puts everything back when you switch it off. Parts can only be
changed while it is off.

- **Keep the flashlight off** needs the overlay service.
- **Keep notification LEDs off** needs root. A restart ends it.
- The tile puts the same switch into Android's Quick Settings.

**How it works:** the app saves how each part is set, switches it with a command such as `cmd uimode night yes`, and puts the saved values back at the
end.
