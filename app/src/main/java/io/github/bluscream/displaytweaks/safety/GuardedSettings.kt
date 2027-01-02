package io.github.bluscream.displaytweaks.safety

import android.content.Context
import android.provider.Settings
import android.util.Log
import io.github.bluscream.displaytweaks.audio.AudioRange
import io.github.bluscream.displaytweaks.audio.gainFactor
import io.github.bluscream.displaytweaks.color.ColorAdjustment
import io.github.bluscream.displaytweaks.color.ColorEngine
import io.github.bluscream.displaytweaks.display.Borders
import io.github.bluscream.displaytweaks.display.DisplayController
import io.github.bluscream.displaytweaks.display.Overrides
import io.github.bluscream.displaytweaks.display.Rotation
import io.github.bluscream.displaytweaks.display.RotationController
import io.github.bluscream.displaytweaks.display.ScreenSize
import io.github.bluscream.displaytweaks.display.UnderscanController
import io.github.bluscream.displaytweaks.display.WindowOverrides
import io.github.bluscream.displaytweaks.display.bordersCommand
import io.github.bluscream.displaytweaks.display.panelSize
import io.github.bluscream.displaytweaks.display.restoreCommand
import io.github.bluscream.displaytweaks.display.rotationCommand
import io.github.bluscream.displaytweaks.light.LightKeys
import io.github.bluscream.displaytweaks.overlay.Effects
import io.github.bluscream.displaytweaks.overlay.EffectsStore
import io.github.bluscream.displaytweaks.overlay.ZoomFrame
import io.github.bluscream.displaytweaks.privilege.Privileges
import io.github.bluscream.displaytweaks.rotation.SensorMode
import io.github.bluscream.displaytweaks.settings.SettingKey
import io.github.bluscream.displaytweaks.settings.SystemSettings

/** The names under which an unconfirmed setting is written down. */
object Guard {
    const val SCREEN = "screen"
    const val BORDERS = "borders"
    const val ROTATION = "rotation"
    const val BRIGHTNESS = "brightness"
    const val EXTRA_DIM = "extra_dim"
    const val INVERSION = "inversion"
    const val ZOOM = "zoom"
    const val TINT = "tint"
    const val COLOR = "color"
    const val GAIN = "gain"
}

/** Everything is created late: before the device is unlocked, most of it can't be. */
fun guardedSettings(context: Context): List<Guarded> {
    val settings = lazy { SystemSettings(context) }
    val store = lazy { EffectsStore.of(context) }
    return listOf(
        GuardedScreen(context),
        GuardedBorders(context),
        GuardedRotation(lazy { RotationController(context, settings.value) }, settings),
        GuardedGain(lazy { AudioRange.of(context) }),
        GuardedRows(Guard.BRIGHTNESS, listOf(LightKeys.BRIGHTNESS, LightKeys.AUTO_BRIGHTNESS), context, settings),
        GuardedRows(Guard.EXTRA_DIM, listOf(LightKeys.EXTRA_DIM, LightKeys.EXTRA_DIM_LEVEL), context, settings),
        GuardedRows(Guard.INVERSION, listOf(LightKeys.INVERSION), context, settings),
        GuardedEffects(Guard.ZOOM, store, { listOf(zoomPercent.toFloat(), shiftX, shiftY) }, { (zoom, x, y) ->
            copy(zoomPercent = zoom.toInt(), shiftX = x, shiftY = y)
        }) { if (it.zoomPercent == 0 && Privileges.active() != null) ZoomFrame(settings.value).restore() else null },
        GuardedEffects(Guard.TINT, store, { listOf(darkPercent, whitePercent, filterPercent, filterHue).map(Int::toFloat) }, { saved ->
            // Older versions wrote down only the first two.
            fun at(index: Int) = saved.getOrNull(index)?.toInt() ?: 0
            copy(darkPercent = at(0), whitePercent = at(1), filterPercent = at(2), filterHue = at(3))
        }),
        GuardedEffects(Guard.COLOR, store, { color.run { listOf(gain, contrast, saturation, red, green, blue) } }, {
            copy(color = ColorAdjustment(it[0], it[1], it[2], it[3], it[4], it[5]))
        }) { ColorEngine(context).apply(it.color) },
    )
}

private const val NONE = "-"

/** For example "1080x2340 420", with "-" for the panel's own value. */
fun Overrides.toText() = "${size?.run { "${width}x$height" } ?: NONE} ${density ?: NONE}"

fun overridesFrom(text: String): Overrides {
    val (size, density) = text.split(' ')
    return Overrides(
        size.takeIf { it != NONE }?.split('x')?.let { (width, height) -> ScreenSize(width.toInt(), height.toInt()) },
        density.toIntOrNull(),
    )
}

/** Without the permission, an unconfirmed change couldn't be undone after a restart, when no shell is running yet. */
private fun grantForRestart(context: Context): String? {
    if (Privileges.canWriteSecureSettings(context)) return null
    val granted = Privileges.grantSecureSettings(context)
    return if (granted.ok) null else "The safety permission can't be granted: ${granted.output}"
}

private class GuardedScreen(private val context: Context) : Guarded {
    private val controller = DisplayController()
    override val id = Guard.SCREEN

    override fun prepare() = grantForRestart(context)

    override fun read() = controller.read()?.overrides?.toText()
    override fun restore(saved: String) = controller.write(overridesFrom(saved))
    override fun command(saved: String) = restoreCommand(overridesFrom(saved))

    override fun restoreAtBoot(saved: String): Boolean = try {
        WindowOverrides.apply(overridesFrom(saved))
        true
    } catch (e: ReflectiveOperationException) {
        // The record stays, so it is tried again once there is a shell.
        Log.e("Safeguard", "Can't undo the unconfirmed display change", e)
        false
    }
}

/** The sides, followed by the size of the panel, which the command needs. */
private class GuardedBorders(private val context: Context) : Guarded {
    private val controller = UnderscanController()
    override val id = Guard.BORDERS

    private fun parse(saved: String) = saved.split(' ').map(String::toInt).let { Borders(it[0], it[1], it[2], it[3]) to ScreenSize(it[4], it[5]) }

    override fun read(): String {
        val panel = panelSize(context)
        return controller.read().run { "$left $top $right $bottom ${panel.width} ${panel.height}" }
    }

    override fun restore(saved: String) = parse(saved).let { (borders, panel) -> controller.set(borders, panel) }
    override fun command(saved: String) = parse(saved).let { (borders, panel) -> bordersCommand(borders, panel) }
}

private class GuardedRotation(private val controller: Lazy<RotationController>, private val settings: Lazy<SystemSettings>) : Guarded {
    override val id = Guard.ROTATION

    private fun parse(saved: String) = saved.split(' ').let { parts ->
        // The last one is missing in what an older version wrote down.
        Rotation(parts[0].toIntOrNull(), parts[1].toBoolean(), parts[2].toBoolean(), SensorMode.entries.firstOrNull { it.name == parts.getOrNull(3) })
    }

    override fun read(): String? {
        // What can't be read would look like a fixed rotation.
        settings.value.readOrNull(Rotation.KEYS) ?: return null
        return controller.value.read().run { "${degrees ?: NONE} $forced $ignoringApps ${sensor ?: NONE}" }
    }

    override fun restore(saved: String) = controller.value.set(parse(saved))
    override fun command(saved: String) = rotationCommand(parse(saved))
}

/** Going back is always to no change at all: what was loud before may be too loud now. The boost ends with the app anyway. */
private class GuardedGain(private val range: Lazy<AudioRange>) : Guarded {
    override val id = Guard.GAIN
    override fun read() = "${range.value.read() ?: 0}"
    override fun restore(saved: String) = range.value.set(saved.toInt().coerceAtMost(0))
    override fun command(saved: String) = "service call media.audio_flinger 7 f ${gainFactor(saved.toInt().coerceAtMost(0))}"
}

/** One line for each row: "secure/name=1", without "=" where it isn't set. */
fun rowsToText(keys: List<SettingKey>, values: Map<SettingKey, String>) = keys.joinToString("\n") { key -> "$key" + values[key]?.let { "=$it" }.orEmpty() }

fun rowsFrom(text: String): Map<SettingKey, String?> = text.lines().associate { line ->
    val (namespace, name) = line.substringBefore('=').split('/')
    SettingKey(namespace, name) to line.substringAfter('=', "").takeIf { '=' in line }
}

fun rowsCommand(text: String) = rowsFrom(text).entries.joinToString("; ") { (key, value) ->
    if (value == null) "settings delete ${key.namespace} ${key.name}" else "settings put ${key.namespace} ${key.name} \"$value\""
}

private class GuardedRows(
    override val id: String,
    private val keys: List<SettingKey>,
    private val context: Context,
    private val settings: Lazy<SystemSettings>,
) : Guarded {
    private val isSecure = keys.all { it.namespace == "secure" }

    override fun prepare() = if (isSecure) grantForRestart(context) else null
    override fun read() = settings.value.readOrNull(keys)?.let { rowsToText(keys, it) }
    override fun restore(saved: String) = rowsFrom(saved).firstNotNullOfOrNull { (key, value) -> settings.value.write(key, value) }
    override fun command(saved: String) = rowsCommand(saved)

    /** The app's own permission covers only one of Android's tables. */
    override fun restoreAtBoot(saved: String): Boolean {
        if (!isSecure || !Privileges.canWriteSecureSettings(context)) return false
        return rowsFrom(saved).all { (key, value) -> Settings.Secure.putString(context.contentResolver, key.name, value) }
    }
}

/** A part of what the app draws or computes itself. [after] does what the service doesn't do by itself. */
class GuardedEffects(
    override val id: String,
    private val store: Lazy<EffectsStore>,
    private val take: Effects.() -> List<Float>,
    private val with: Effects.(List<Float>) -> Effects,
    private val after: (Effects) -> String? = { null },
) : Guarded {
    /** The saved state, because the one on the screen may belong to a finger that is still moving a slider. */
    override fun read() = store.value.saved().take().joinToString(" ")

    override fun restoreAtStart(saved: String) = store.value.update { it.with(saved.split(' ').map(String::toFloat)) }

    override fun restore(saved: String): String? {
        restoreAtStart(saved)
        return after(store.value.effects.value)
    }
}
