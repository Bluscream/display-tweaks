package io.github.bluscream.displaytweaks.rotation

import android.content.pm.ActivityInfo
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import io.github.bluscream.displaytweaks.R
import io.github.bluscream.displaytweaks.display.Rotation

/** Directions that Android has no setting for. An invisible window asks for them with [orientation], and every app follows. */
enum class SensorMode(val orientation: Int) {
    PORTRAIT(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT),
    LANDSCAPE(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE),
    FULL(ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR),
}

/** What one button, command or chip does. [turns] are quarter turns from upright, for the fixed directions. */
enum class RotationMode(@param:StringRes val label: Int, @param:DrawableRes val icon: Int, val turns: Int? = null, val sensor: SensorMode? = null) {
    GUARD(R.string.rotation_guard, R.drawable.ic_rotation_guard),
    AUTO(R.string.rotation_auto, R.drawable.ic_rotation_auto),
    PORTRAIT(R.string.rotation_portrait, R.drawable.ic_rotation_portrait, turns = 0),
    PORTRAIT_REVERSE(R.string.rotation_portrait_reverse, R.drawable.ic_rotation_portrait_reverse, turns = 2),
    PORTRAIT_SENSOR(R.string.rotation_portrait_sensor, R.drawable.ic_rotation_portrait_sensor, sensor = SensorMode.PORTRAIT),
    LANDSCAPE(R.string.rotation_landscape, R.drawable.ic_rotation_landscape, turns = 1),
    LANDSCAPE_REVERSE(R.string.rotation_landscape_reverse, R.drawable.ic_rotation_landscape_reverse, turns = 3),
    LANDSCAPE_SENSOR(R.string.rotation_landscape_sensor, R.drawable.ic_rotation_landscape_sensor, sensor = SensorMode.LANDSCAPE),
    LOCK(R.string.rotation_lock, R.drawable.ic_lock),
    ;

    companion object {
        val DEFAULT_BUTTONS = entries.toSet() - LOCK

        /** Android counts from the way the screen was built in, and some tablets are built in lying down. */
        fun degrees(turns: Int, isBuiltUpright: Boolean): Int = (turns + if (isBuiltUpright) 0 else 3) % 4 * 90

        /** The direction that [rotation] shows, without [GUARD]. */
        fun of(rotation: Rotation, isBuiltUpright: Boolean): RotationMode = when {
            rotation.sensor == SensorMode.FULL -> AUTO
            rotation.sensor != null -> entries.first { it.sensor == rotation.sensor }
            rotation.degrees == null -> AUTO
            else -> entries.first { it.turns != null && degrees(it.turns, isBuiltUpright) == rotation.degrees }
        }
    }

    /** What [now] becomes. [screenDegrees] is how the screen is turned at the moment. The guard keeps apps from turning it. */
    fun applyTo(now: Rotation, isBuiltUpright: Boolean, screenDegrees: Int): Rotation {
        val isGuarded = now.isGuarded
        fun fixed(degrees: Int) = now.copy(degrees = degrees, forced = isGuarded, sensor = null)
        fun free(isOn: Boolean) = now.copy(degrees = null, forced = false, sensor = SensorMode.FULL.takeIf { isOn })
        return when (this) {
            AUTO -> free(isGuarded)
            LOCK -> fixed(screenDegrees)
            GUARD -> when {
                now.degrees != null -> now.copy(forced = !isGuarded)
                now.sensor == null || now.sensor == SensorMode.FULL -> free(!isGuarded)
                // These two only exist with the guard.
                else -> free(isOn = false)
            }
            else -> if (sensor != null) now.copy(degrees = null, forced = false, sensor = sensor) else fixed(degrees(turns ?: 0, isBuiltUpright))
        }
    }
}
