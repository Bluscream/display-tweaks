package io.github.bluscream.devicetweaks.remote

import io.github.bluscream.devicetweaks.light.Lamp
import kotlin.math.roundToInt

/** Home Assistant's kinds of controls, which the app's own API uses too. */
enum class Kind(val platform: String) {
    SWITCH("switch"), SELECT("select"), NUMBER("number"), BUTTON("button"), LIGHT("light"),

    /** Takes and gives a [Lamp] as JSON. */
    LAMP("light"),
}

/** Home Assistant shows "unknown" for this. */
const val UNKNOWN = "None"
const val ON = "ON"
const val OFF = "OFF"
const val PRESS = "PRESS"

/**
 * One control that others can see and use from afar, for a device whose state is an [S]. [read] is null while the state isn't known, and
 * [write] returns an error, or null on success. [write] only ever gets values that fit the control.
 */
class Entity<S>(
    val id: String,
    val name: String,
    val kind: Kind,
    val options: List<String> = emptyList(),
    val range: IntRange = 0..100,
    val unit: String? = null,
    /** Shown apart from the main controls. */
    val isConfig: Boolean = false,
    /** Added switched off, because few people need it or something else shows it already. */
    val isRare: Boolean = false,
    /** Where the reset button of a number leads to. */
    val default: Int? = null,
    private val read: (S) -> String? = { null },
    /** Also true for a value that was set elsewhere and has no name here, so that it can still be changed. */
    private val canRead: (S) -> Boolean = { read(it) != null },
    private val write: (String) -> String?,
) {
    fun isAvailable(from: S): Boolean = kind == Kind.BUTTON || canRead(from)

    fun state(from: S): String = read(from) ?: if (kind == Kind.LAMP) """{"state":null}""" else UNKNOWN

    /** What [write] gets for [payload], or null when it doesn't fit. */
    private fun fitting(payload: String): String? = when (kind) {
        Kind.SWITCH, Kind.LIGHT -> payload.takeIf { it == ON || it == OFF }
        Kind.SELECT -> payload.takeIf { it in options }
        Kind.NUMBER -> payload.toFloatOrNull()?.takeIf { it.isFinite() }?.roundToInt()?.takeIf { it in range }?.toString()
        Kind.BUTTON -> payload.takeIf { it == PRESS }
        Kind.LAMP -> payload.takeIf { Lamp.command(it, Lamp(isOn = false)) != null }
    }

    fun accepts(payload: String): Boolean = fitting(payload) != null

    /** Carries out what someone sent. */
    fun command(payload: String): String? = fitting(payload).let { if (it == null) "$name can't be set to that." else write(it) }

    companion object {
        fun <S> switch(
            id: String, name: String, isConfig: Boolean = false, isRare: Boolean = false,
            read: (S) -> Boolean?, write: (Boolean) -> String?,
        ) = Entity<S>(
            id, name, Kind.SWITCH, isConfig = isConfig, isRare = isRare,
            read = { state -> read(state)?.let { if (it) ON else OFF } }, write = { write(it == ON) },
        )

        fun <S> light(id: String, name: String, read: (S) -> Boolean?, write: (Boolean) -> String?) = Entity<S>(
            id, name, Kind.LIGHT, read = { state -> read(state)?.let { if (it) ON else OFF } }, write = { write(it == ON) },
        )

        /** With a brightness, and a colour if it [isColored]. */
        fun <S> lamp(id: String, name: String, isColored: Boolean, read: (S) -> Lamp?, write: (String) -> String?) =
            Entity<S>(id, name, Kind.LAMP, options = listOf(if (isColored) "rgb" else "brightness"), read = { read(it)?.write() }, write = write)

        fun <S> button(id: String, name: String, isRare: Boolean = false, press: () -> String?) =
            Entity<S>(id, name, Kind.BUTTON, isRare = isRare) { press() }

        fun <S> number(
            id: String, name: String, range: IntRange, unit: String? = "%", default: Int? = null,
            read: (S) -> Int?, write: (Int) -> String?,
        ) = Entity<S>(
            id, name, Kind.NUMBER, range = range, unit = unit, default = default,
            read = { read(it)?.toString() }, write = { write(it.toInt()) },
        )

        /** [options] maps what is shown to what is stored. A stored value without a name counts as unknown. */
        fun <S> select(
            id: String, name: String, options: List<Pair<String, String>>, isConfig: Boolean = false,
            same: (String, String) -> Boolean = { a, b -> a == b }, read: (S) -> String?, write: (String) -> String?,
        ) = Entity<S>(
            id, name, Kind.SELECT, options.map { it.first }, isConfig = isConfig,
            read = { state -> read(state)?.let { stored -> options.firstOrNull { same(it.second, stored) }?.first } },
            canRead = { read(it) != null },
            write = { shown -> write(options.first { it.first == shown }.second) },
        )
    }
}
