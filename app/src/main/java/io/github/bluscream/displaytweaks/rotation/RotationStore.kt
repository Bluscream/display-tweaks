package io.github.bluscream.displaytweaks.rotation

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** [sensor] and [forced] are what was set last; the rest is the user's choice for the notification. */
data class RotationSettings(
    val sensor: SensorMode? = null,
    val forced: Boolean = false,
    val showsNotification: Boolean = false,
    val buttons: Set<RotationMode> = RotationMode.DEFAULT_BUTTONS,
)

class RotationStore private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("rotation_buttons", Context.MODE_PRIVATE)
    private val mutable = MutableStateFlow(
        RotationSettings(
            sensor = prefs.getString(SENSOR, null)?.let { name -> SensorMode.entries.firstOrNull { it.name == name } },
            forced = prefs.getBoolean(FORCED, false),
            showsNotification = prefs.getBoolean(SHOWS, false),
            buttons = prefs.getString(BUTTONS, null)?.split(' ')?.mapNotNull { name -> RotationMode.entries.firstOrNull { it.name == name } }?.toSet()
                ?: RotationMode.DEFAULT_BUTTONS,
        ),
    )
    val settings = mutable.asStateFlow()

    fun update(change: RotationSettings.() -> RotationSettings) = synchronized(this) {
        val next = settings.value.change()
        prefs.edit(commit = true) {
            putString(SENSOR, next.sensor?.name)
            putBoolean(FORCED, next.forced)
            putBoolean(SHOWS, next.showsNotification)
            putString(BUTTONS, next.buttons.joinToString(" ") { it.name })
        }
        mutable.value = next
    }

    companion object {
        private const val SENSOR = "sensor"
        private const val FORCED = "forced"
        private const val SHOWS = "notification"
        private const val BUTTONS = "buttons"

        @Volatile
        private var instance: RotationStore? = null

        fun of(context: Context): RotationStore = instance ?: synchronized(this) {
            instance ?: RotationStore(context.applicationContext).also { instance = it }
        }
    }
}
