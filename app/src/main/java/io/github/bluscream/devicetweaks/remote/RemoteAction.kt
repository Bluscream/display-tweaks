package io.github.bluscream.devicetweaks.remote

import android.content.Context
import android.media.AudioManager
import androidx.annotation.StringRes
import io.github.bluscream.devicetweaks.R
import io.github.bluscream.devicetweaks.apps.RefreezeService
import io.github.bluscream.devicetweaks.power.PowerAction
import io.github.bluscream.devicetweaks.power.PowerControl
import io.github.bluscream.devicetweaks.privilege.DeviceOwner
import io.github.bluscream.devicetweaks.privilege.Privileges
import io.github.bluscream.devicetweaks.vr.Headset

/**
 * Buttons that only make sense from afar, so the app itself doesn't have them. [commands] run one after the other as
 * shell or root; the actions without any are carried out by [RemoteControl].
 */
enum class RemoteAction(
    @param:StringRes val label: Int,
    vararg val commands: String,
    /** Horizon OS has no lock screen, home screen or status bar like Android's. */
    val onQuest: Boolean = false,
) {
    WAKE(R.string.remote_wake, "input keyevent KEYCODE_WAKEUP", onQuest = true),
    SLEEP(R.string.remote_sleep, "input keyevent KEYCODE_SLEEP"),

    /** Android still asks for a PIN, pattern or password where there is one. */
    UNLOCK(R.string.remote_unlock, "input keyevent KEYCODE_WAKEUP", "wm dismiss-keyguard"),
    LOCK(R.string.remote_lock),
    HOME(R.string.remote_home, "input keyevent KEYCODE_HOME"),
    BACK(R.string.remote_back, "input keyevent KEYCODE_BACK"),
    NOTIFICATIONS(R.string.remote_notifications, "cmd statusbar expand-notifications"),
    CLOSE_PANELS(R.string.remote_close_panels, "cmd statusbar collapse"),
    SCREENSHOT(R.string.remote_screenshot, "input keyevent KEYCODE_SYSRQ"),
    PLAY_PAUSE(R.string.remote_play_pause, "cmd media_session dispatch play-pause", onQuest = true),
    NEXT(R.string.remote_next, "cmd media_session dispatch next", onQuest = true),
    PREVIOUS(R.string.remote_previous, "cmd media_session dispatch previous", onQuest = true),
    VOLUME_UP(R.string.remote_volume_up, onQuest = true),
    VOLUME_DOWN(R.string.remote_volume_down, onQuest = true),
    END_BACKGROUND(R.string.remote_end_background, "am kill-all", onQuest = true),
    REFREEZE(R.string.remote_refreeze, onQuest = true),
    ;

    companion object {
        fun offered(isQuest: Boolean) = entries.filter { it.onQuest || !isQuest }
    }
}

/** From afar nobody can switch the device on again, or lead it out of these two. */
private val POWER_RARE = setOf(PowerAction.POWER_OFF, PowerAction.RECOVERY, PowerAction.BOOTLOADER)

/** Their ids, for those who must not even be offered them. */
val NO_WAY_BACK = POWER_RARE.map(::idOf).toSet()

private fun idOf(action: PowerAction) = "power_${action.name.lowercase()}"

class RemoteControl(private val context: Context) {
    private val power = PowerControl.of(context)
    private val audio = context.getSystemService(AudioManager::class.java)

    fun <S> controls(): List<Placed<S>> = buttons<S>() + Placed(volume(), MEDIA)

    private fun <S> volume() = Entity.number<S>(
        "media_volume", context.getString(R.string.remote_volume), 0..audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC), unit = null,
        read = { audio.getStreamVolume(AudioManager.STREAM_MUSIC) },
    ) { level -> setVolume { setStreamVolume(AudioManager.STREAM_MUSIC, level, AudioManager.FLAG_SHOW_UI) } }

    private fun <S> buttons(): List<Placed<S>> =
        RemoteAction.offered(Headset.of(context) != null).map { action ->
            Placed(Entity.button<S>("do_${action.name.lowercase()}", context.getString(action.label)) { run(action) }, action.place)
        } + PowerAction.offered(context, locked = false).map { action ->
            val button = Entity.button<S>(idOf(action), context.getString(action.label), isRare = action in POWER_RARE) {
                power.run(action)
            }
            Placed(button, POWER)
        }

    /** Returns an error, or null. Blocks. */
    private fun run(action: RemoteAction): String? = when (action) {
        RemoteAction.LOCK -> lock()
        RemoteAction.REFREEZE -> RefreezeService.freezeNow(context)
        RemoteAction.VOLUME_UP -> changeVolume(AudioManager.ADJUST_RAISE)
        RemoteAction.VOLUME_DOWN -> changeVolume(AudioManager.ADJUST_LOWER)
        else -> action.commands.firstNotNullOfOrNull { command ->
            Privileges.exec(*command.split(' ').toTypedArray()).let { if (it.ok) null else it.output }
        }
    }

    /** Not with the volume keys: Android only shows the slider for the first press. */
    private fun changeVolume(direction: Int) =
        setVolume { adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI) }

    private fun setVolume(change: AudioManager.() -> Unit): String? {
        if (audio.isVolumeFixed) return context.getString(R.string.remote_volume_fixed)
        audio.change()
        return null
    }

    /** The shell can only turn the screen off, and whether that locks it at once is a setting. */
    private fun lock(): String? {
        val locked = DeviceOwner(context).call { manager, _ -> manager.lockNow() }
        return if (locked != null) null else context.getString(R.string.remote_lock_needs_owner)
    }
}
