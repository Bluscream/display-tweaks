package io.github.bluscream.devicetweaks.network

import io.github.bluscream.devicetweaks.apps.GAME_FRAME_RATES
import io.github.bluscream.devicetweaks.apps.GAME_SCALES
import org.json.JSONObject

/** What can be done with one app. [link] names what to open in it, as the list of targets gives it. */
sealed interface AppOrder {
    data class Freeze(val on: Boolean) : AppOrder
    data class Mute(val on: Boolean) : AppOrder
    data class PauseOthers(val on: Boolean) : AppOrder
    data class Notifications(val on: Boolean) : AppOrder

    /** Null leaves it to the game, as with [Fps]. */
    data class Scale(val scale: String?) : AppOrder
    data class Fps(val fps: Int?) : AppOrder
    data class OnButton(val link: String, val on: Boolean) : AppOrder
    data class Launch(val link: String) : AppOrder
    data class Shortcut(val link: String) : AppOrder
    data object Firewall : AppOrder

    companion object {
        /** From `{"action": ..., "value": ..., "link": ...}`. Throws an [HttpException] for anything else. */
        fun of(body: JSONObject): AppOrder {
            val value = body.opt("value").takeIf { it != JSONObject.NULL }
            fun on() = value as? Boolean ?: throw HttpException(BAD_REQUEST, "Send true or false as value.")
            fun link() = (body.opt("link") as? String)?.takeIf { it.isNotEmpty() } ?: throw HttpException(BAD_REQUEST, "Send a link from the targets of this app.")
            return when (body.opt("action")) {
                "freeze" -> Freeze(on())
                "mute" -> Mute(on())
                "pauseOthers" -> PauseOthers(on())
                "notifications" -> Notifications(on())
                "scale" -> Scale(oneOf(GAME_SCALES, value))
                "fps" -> Fps(oneOf(GAME_FRAME_RATES, value))
                "button" -> OnButton(link(), on())
                "launch" -> Launch(link())
                "shortcut" -> Shortcut(link())
                "firewall" -> Firewall
                else -> throw HttpException(BAD_REQUEST, "There is no such action.")
            }
        }

        private fun <T> oneOf(all: List<T>, value: Any?): T = all.firstOrNull { it == value }
            ?: if (value == null) all.first { it == null } else throw HttpException(BAD_REQUEST, "Send null or one of: ${all.filterNotNull().joinToString()}.")
    }
}
