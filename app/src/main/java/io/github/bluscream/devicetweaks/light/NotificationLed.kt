package io.github.bluscream.devicetweaks.light

import io.github.bluscream.devicetweaks.privilege.Privileges
import org.json.JSONException
import org.json.JSONObject
import kotlin.math.roundToInt

private const val FULL = 255
private const val RED = "red"
private const val GREEN = "green"
private const val BLUE = "blue"
private const val WHITE = "white"
private val COLORS = listOf(RED, GREEN, BLUE)

/** A lamp as Home Assistant describes it. [color] is null for one that has a single colour. */
data class Lamp(val isOn: Boolean, val brightness: Int = FULL, val color: List<Int>? = null) {
    fun write(): String = JSONObject().put("state", if (isOn) "ON" else "OFF").apply {
        if (isOn) put("brightness", brightness)
        if (isOn && color != null) put("color_mode", "rgb").put("color", JSONObject().put("r", color[0]).put("g", color[1]).put("b", color[2]))
        if (isOn && color == null) put("color_mode", "brightness")
    }.toString()

    /** What each LED gets, from 0 to 255. */
    fun levels(names: List<String>): Map<String, Int> = names.associateWith { name ->
        val share = color?.getOrNull(COLORS.indexOf(name)) ?: FULL
        if (isOn) (share * brightness / FULL.toFloat()).roundToInt() else 0
    }

    companion object {
        /** A command only names what changes, so the rest stays as it was [before]. Null for nonsense. */
        fun command(payload: String, before: Lamp): Lamp? = try {
            val json = JSONObject(payload)
            val brightness = if (json.has("brightness")) json.getInt("brightness") else before.brightness
            val color = json.optJSONObject("color")?.let { listOf(it.getInt("r"), it.getInt("g"), it.getInt("b")) } ?: before.color
            when {
                brightness !in 0..FULL || color.orEmpty().any { it !in 0..FULL } -> null
                json.getString("state") == "ON" -> Lamp(isOn = true, brightness.coerceAtLeast(1), color)
                json.getString("state") == "OFF" -> before.copy(isOn = false)
                else -> null
            }
        } catch (_: JSONException) {
            null
        }

        fun of(levels: Map<String, Int>): Lamp {
            val brightest = levels.values.maxOrNull() ?: 0
            val color = COLORS.mapNotNull(levels::get).takeIf { it.size == COLORS.size && brightest > 0 }?.map { (it * FULL / brightest.toFloat()).roundToInt() }
            return Lamp(brightest > 0, brightest.coerceAtLeast(1), color)
        }
    }
}

/** "red 12 255" for each LED: its name, level and highest level. The level comes back out of 255. */
fun parseLevels(output: String): Map<String, Int> = output.lines().mapNotNull { line ->
    val (name, level, most) = line.trim().split(' ').takeIf { it.size == 3 } ?: return@mapNotNull null
    val highest = most.toIntOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null
    level.toIntOrNull()?.let { name to (it * FULL / highest).coerceIn(0, FULL) }
}.toMap()

/** The LED for notifications, through the kernel. Needs root. Android takes it back with the next notification. Blocks. */
class NotificationLed {
    /** What it was set to last, because a lamp that is off has no colour to read. */
    private var last = Lamp(isOn = false)

    /** Red, green and blue together, or the white one alone. Null without an LED or without root. */
    val names: List<String>? by lazy {
        val found = if (Privileges.hasRoot()) levels().keys else emptySet()
        COLORS.takeIf { found.containsAll(it) } ?: listOf(WHITE).takeIf { WHITE in found }
    }
    val isColored get() = names == COLORS

    fun read(): Lamp? = names?.let { wanted -> Lamp.of(levels().filterKeys { it in wanted }) }?.also { if (it.isOn) last = it }

    /** Returns an error, or null on success. */
    fun set(payload: String): String? {
        val leds = names ?: return "There is no LED."
        val lamp = Lamp.command(payload, if (isColored && last.color == null) last.copy(color = COLORS.map { FULL }) else last) ?: return "The LED can't be set to that."
        val script = lamp.levels(leds).entries.joinToString("\n") { (name, level) ->
            "echo \$(( $level * \$(cat $FOLDER/$name/max_brightness) / $FULL )) > $FOLDER/$name/brightness"
        }
        val result = root(script)
        if (result.ok) last = lamp
        return if (result.ok) null else "The LED can't be changed: ${result.output}"
    }

    private fun levels() = parseLevels(
        root(
            "for n in ${(COLORS + WHITE).joinToString(" ")}; do [ -f $FOLDER/\$n/brightness ] && " +
                "echo \$n \$(cat $FOLDER/\$n/brightness) \$(cat $FOLDER/\$n/max_brightness); done; true",
        ).output,
    )

    private fun root(script: String) = Privileges.execAsRoot(listOf("sh", "-c", script))

    private companion object {
        const val FOLDER = "/sys/class/leds"
    }
}
